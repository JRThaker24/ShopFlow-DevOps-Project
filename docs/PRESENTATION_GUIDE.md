# ShopFlow presentation guide

| Part | Topic |
|---|---|
| [1](#1-live-helm-demo) | Live Helm demo: every command |
| [2](#2-how-the-build-pipeline-makes-two-tags) | How the build pipeline makes two tags and `build-info.json` |
| [3](#3-the-imagetag-parameter-in-the-release-pipeline) | The `imageTag` parameter in the release pipeline |
| [4](#4-the-dockerfile-line-by-line) | The Dockerfile, line by line |
| [5](#5-how-pvc-and-pv-connect-to-a-deployment-and-to-our-statefulset) | PVC and PV with a Deployment, and in our StatefulSet |
| [6](#6-likely-questions-and-short-answers) | Likely questions and short answers |

---

# 1. Live Helm demo

## Read this first: version 1.0.0 does not run on AKS

| Image | Built on | CPU type | Runs on AKS (`amd64`)? |
|---|---|---|---|
| `1.0.0` | The Mac | `arm64` only | **No** |
| `1.0.1`, `1.0.2`, `1.0.3`, `1.0.5` | - | Not in the registry | No |
| `1.0.4` | The build pipeline (`--platform linux/amd64`) | `amd64` | **Yes** |

So the demo starts with `1.0.4`. Then `1.0.0` becomes the "bad release", and `helm rollback` saves us. This shows *why* rollback exists.
If you want the order 1.0.x → 1.0.4 → back, use [the other order](#the-other-order-older-version-first) below.

## Before you start

Run everything from the project folder. Open **three terminals**: one for commands, one to watch pods, one for the browser connection.

Check that you are on AKS (expected: `shopflow-k8-cluster`):

```bash
kubectl config current-context
```

Create the new namespace:

```bash
kubectl create namespace shopflow-test
```

Copy the image pull secret into it. AKS needs it to download the image. The secret is never shown on the screen:

```bash
kubectl get secret ghcr-pull-secret -n shopflow -o json | jq '{apiVersion,kind,type,data,metadata:{name:.metadata.name}}' | kubectl create -n shopflow-test -f -
```

**Terminal 2**, watch the pods live:

```bash
kubectl get pods -n shopflow-test -w
```

## Step 1: check the chart before installing

`lint` looks for mistakes. `template` prints the final YAML and creates nothing.

```bash
helm lint ./shopflow-test-helm-chart -f values-aks.yaml
```

```bash
helm template shopflow-demo ./shopflow-test-helm-chart -n shopflow-test -f values-aks.yaml --set image.tag=1.0.4
```

## Step 2: install version 1.0.4 (revision 1)

```bash
helm install shopflow-demo ./shopflow-test-helm-chart \
  -n shopflow-test \
  -f values-aks.yaml \
  --set image.tag=1.0.4 \
  --set probes.startup.initialDelaySeconds=10 \
  --set probes.startup.periodSeconds=5 \
  --set probes.liveness.initialDelaySeconds=10 \
  --set probes.readiness.periodSeconds=5 \
  --set storage.storageClass.reclaimPolicy=Delete
```

| Part | Meaning |
|---|---|
| `shopflow-demo` | The release name. All objects get this name |
| `-f values-aks.yaml` | AKS settings on top of the chart's defaults |
| `--set image.tag=1.0.4` | One value from the command line. `--set` wins over every file |
| `probes...` | Only for the demo: health checks start sooner, so we wait less |
| `reclaimPolicy=Delete` | Only for the demo: the Azure disks are removed when we clean up. The real app uses `Retain` |

Wait until all pods are ready:

```bash
kubectl rollout status statefulset/shopflow-demo -n shopflow-test
```

Show everything that one command created:

```bash
kubectl get statefulset,pods,svc,hpa,pvc -n shopflow-test
```

**Say:** "Helm created the StatefulSet, two Services, the ConfigMap, the autoscaler and one disk per pod."

## Step 3: open the shop

**Terminal 3.** The loop connects again by itself when a pod restarts:

```bash
while true; do kubectl port-forward -n shopflow-test svc/shopflow-demo 8090:80; sleep 1; done
```

Open <http://localhost:8090>, or check the version from a terminal (expected: `Version 1.0.4`):

```bash
curl -s -b shopflow_user=asha http://localhost:8090/ | grep -o 'Version [0-9.]*'
```

## Step 4: autoscaling off, 3 fixed replicas (revision 2)

```bash
helm upgrade shopflow-demo ./shopflow-test-helm-chart -n shopflow-test --reuse-values --set autoscaling.enabled=false --set replicaCount=3
```

```bash
kubectl get statefulset,hpa,pods,pvc -n shopflow-test
```

Expected: the HPA is gone, the StatefulSet wants 3 pods, and there is a third PVC for the third pod.

**Say:** "`replicaCount` works only when autoscaling is off. When it is on, the chart leaves `replicas` out, so Helm and the HPA do not fight over the same number."

`--reuse-values` means: keep every setting from the last release, change only what I type now. Without it, the earlier `--set` values are lost.

## Step 5: maintenance mode on (revision 3)

```bash
helm upgrade shopflow-demo ./shopflow-test-helm-chart -n shopflow-test --reuse-values --set app.maintenanceEnabled=true
```

```bash
kubectl rollout status statefulset/shopflow-demo -n shopflow-test
```

```bash
curl -s -o /dev/null -w '%{http_code}\n' -b shopflow_user=asha http://localhost:8090/
```

Expected: `503`, and the maintenance page in the browser. Pods stay healthy, because the health check paths are not blocked.

## Step 6: first rollback (revision 4)

```bash
helm history shopflow-demo -n shopflow-test
```

```bash
helm rollback shopflow-demo -n shopflow-test
```

No number means "the revision before this one". `helm rollback shopflow-demo 2 -n shopflow-test` goes to an exact revision.

```bash
kubectl rollout status statefulset/shopflow-demo -n shopflow-test
```

The shop answers `200` again.

## Step 7: a bad release, then rollback (revisions 5 and 6)

```bash
helm upgrade shopflow-demo ./shopflow-test-helm-chart -n shopflow-test --reuse-values --set image.tag=1.0.0
```

```bash
kubectl get pods -n shopflow-test
```

Expected: only the **last** pod, `shopflow-demo-2`, fails with `ErrImagePull` or `ImagePullBackOff`. Pods 0 and 1 still run 1.0.4, so users see no problem. Show the reason:

```bash
kubectl describe pod shopflow-demo-2 -n shopflow-test | tail -8
```

The message says that no image matches the platform. Now save it:

```bash
helm rollback shopflow-demo -n shopflow-test
```

```bash
kubectl rollout status statefulset/shopflow-demo -n shopflow-test
```

If `shopflow-demo-2` stays broken after the rollback, delete it. The StatefulSet creates it again from the good version:

```bash
kubectl delete pod shopflow-demo-2 -n shopflow-test
```

**Say:** "A StatefulSet updates one pod at a time, from the highest number down. It stops at the first pod that is not healthy. Rollback does not erase history: it creates a new revision with the old settings."

## Step 8: the audit log survives a pod restart

```bash
kubectl exec -n shopflow-test shopflow-demo-0 -- tail -2 /var/log/shopflow/audit.log
```

```bash
kubectl delete pod shopflow-demo-0 -n shopflow-test
```

When the pod is ready again, run the first command again. The old lines are still there, because the new `shopflow-demo-0` gets the same PVC.

## More `--set` options this chart supports

Add any of these to `helm upgrade shopflow-demo ./shopflow-test-helm-chart -n shopflow-test --reuse-values`:

| Option | What changes |
|---|---|
| `--set image.tag=1.0.4` | Application version |
| `--set replicaCount=4` | Number of pods (autoscaling must be off) |
| `--set autoscaling.enabled=true --set autoscaling.minReplicas=2 --set autoscaling.maxReplicas=6` | Autoscaler and its limits |
| `--set autoscaling.targetCPUUtilizationPercentage=50` | Add pods earlier |
| `--set app.maintenanceEnabled=true` | Maintenance page (503) |
| `--set app.deploymentColor=green` | Colour written in the logs |
| `--set app.environment=demo` | Environment name in the logs |
| `--set-string app.extraConfig.MY_SETTING=hello` | Any extra environment variable |
| `--set resources.requests.cpu=300m` | CPU reserved for each pod |
| `--set podAnnotations.reason=demo` | A note on the pods. It also restarts them |
| `--set terminationGracePeriodSeconds=45` | More time to stop cleanly |

**Cannot be changed after the install** (Kubernetes refuses): `storage.size`, `storage.volumeName`, `storage.storageClass.name`, `podManagementPolicy`.

Useful commands to show:

```bash
helm get values shopflow-demo -n shopflow-test
```

```bash
helm get manifest shopflow-demo -n shopflow-test
```

```bash
helm list -A
```

Test an upgrade without changing anything:

```bash
helm upgrade shopflow-demo ./shopflow-test-helm-chart -n shopflow-test --reuse-values --set replicaCount=5 --dry-run=server
```

## If something goes wrong

| Problem | Do this |
|---|---|
| `ImagePullBackOff` with 1.0.4 | The secret is missing. Run the "Copy the image pull secret" command again, then delete the pod |
| Pod stays `Pending` | `kubectl describe pod <name> -n shopflow-test`. The Azure disk may still be attaching. Wait a little |
| Browser cannot connect | A pod is restarting. The loop in terminal 3 connects again |
| `conflict ... .spec.replicas` | The HPA owns that number. Add `--force-conflicts` to the same command |

## Clean up

```bash
helm uninstall shopflow-demo -n shopflow-test
```

```bash
kubectl get pvc -n shopflow-test
```

**Say:** "The PVCs are still here. Helm does not delete them, so an uninstall by mistake does not lose data."

Deleting the namespace removes the PVCs. The Azure disks go too, because this demo used `reclaimPolicy=Delete`:

```bash
kubectl delete namespace shopflow-test
```

```bash
kubectl get pv | grep shopflow-test
```

Expected after a short wait: no lines.

## The other order: older version first

This needs one new image, because no older version runs on AKS. It is the same code with an older version number, so say that if someone asks.
Docker Desktop is paused now: click the whale icon, then **Resume**. **I did not test this build.** It can be slow, because the Mac must imitate another CPU and the tests run inside the build. Start it well before the talk.

```bash
docker buildx build --platform linux/amd64 --build-arg APP_VERSION=1.0.3 --build-arg GIT_SHA=$(git rev-parse --short=7 HEAD) -t ghcr.io/jrthaker24/shopflow:1.0.3 --push .
```

Then:

1. Step 2 with `--set image.tag=1.0.3`. The page shows `Version 1.0.3`.
2. Upgrade:

```bash
helm upgrade shopflow-demo ./shopflow-test-helm-chart -n shopflow-test --reuse-values --set image.tag=1.0.4
```

3. The page shows `Version 1.0.4`. Go back:

```bash
helm rollback shopflow-demo -n shopflow-test
```

4. The page shows `Version 1.0.3` again.

---

# 2. How the build pipeline makes two tags

**Picture it like a parcel.** One parcel gets two labels. The first is short and easy to say: `1.0.4`. The second adds the exact recipe used: `1.0.4-4c7c436`. Two labels, one parcel.

This is real. Both tags in our registry have the same digest (the fingerprint of the image):

```text
1.0.4          -> sha256:a5cdfb7c782d3e28...
1.0.4-4c7c436  -> sha256:a5cdfb7c782d3e28...
```

## Where the number comes from

```yaml
variables:
  majorMinor: '1.0'
  patch: $[counter(variables['majorMinor'], 0)]
  imageTag: '$(majorMinor).$(patch)'
  imageRepo: 'jrthaker24/shopflow'
  fullImage: 'ghcr.io/$(imageRepo):$(imageTag)'
```

| Line | Meaning |
|---|---|
| `majorMinor: '1.0'` | We choose this by hand. Change it to `1.1` for a bigger release |
| `patch: $[counter(...)]` | Azure DevOps remembers a number for `1.0` and adds 1 in every run. It starts at 0. With `1.1` it starts at 0 again |
| `imageTag` | Joins both: `1.0` + `.` + `4` = `1.0.4` |
| `imageRepo` | The image name without the registry address |
| `fullImage` | The complete address: `ghcr.io/jrthaker24/shopflow:1.0.4` |

A failed run also uses a number. That is why numbers can be missing in the registry.

## Step A: name the run after the tag

```yaml
- bash: echo "##vso[build.updatebuildnumber]$(imageTag)"
  displayName: 'Name this run after the image tag'
```

| Part | Meaning |
|---|---|
| `echo` | Prints text |
| `##vso[...]` | A secret handshake. The Azure agent reads everything a step prints. A line that starts with `##vso[` is an **order for Azure DevOps**, not normal text |
| `build.updatebuildnumber` | The order: "change the name of this run" |
| `$(imageTag)` | The new name, for example `1.0.4` |

**Purpose:** without it, the run is called something like `20261228.1`. With it, the run is called `1.0.4`. The release pipeline reads this name to know which image to deploy. This small line connects the two pipelines.

## Step B: get the short commit ID

```yaml
- bash: echo "##vso[task.setvariable variable=shortSha]${BUILD_SOURCEVERSION:0:7}"
  displayName: 'Get short commit ID'
```

| Part | Meaning |
|---|---|
| `task.setvariable variable=shortSha` | The order: "create a variable called `shortSha`" |
| `BUILD_SOURCEVERSION` | Azure fills this with the full Git commit ID (40 characters) |
| `${...:0:7}` | Bash cuts the text: start at position 0, take 7 characters |

Real output:

```text
4c7c436c4655d88edfc2b68879c8ab28a7d05bb8   <- full
4c7c436                                    <- after :0:7
```

**Purpose:** each step is a new process and forgets its variables. `setvariable` gives the value to the **next steps** of the same job, which read it as `$(shortSha)`.

**Two kinds of brackets:** `$(imageTag)` is filled in by Azure before Bash starts. `${BUILD_SOURCEVERSION}` is filled in by Bash while it runs.

## Step C: use both tags

```yaml
tags: |
  $(imageTag)
  $(imageTag)-$(shortSha)
```

`|` means "the next lines are a list, one per line". The `Docker@2` task turns each line into one `-t` option:

```text
docker build ... -t ghcr.io/jrthaker24/shopflow:1.0.4 -t ghcr.io/jrthaker24/shopflow:1.0.4-4c7c436 .
```

The push step has the same two lines, so it uploads both labels. The layers are uploaded only once.

| Tag | Why we have it |
|---|---|
| `1.0.4` | Easy for people: "deploy 1.0.4" |
| `1.0.4-4c7c436` | Shows the exact code. `git show 4c7c436` opens it |

## Step D: the script that writes `build-info.json`

```yaml
- bash: |
    set -euo pipefail
    printf '{"image":"%s","gitSha":"%s","buildId":"%s"}\n' \
      "$(fullImage)" "$(Build.SourceVersion)" "$(Build.BuildId)" \
      > "$(Build.ArtifactStagingDirectory)/build-info.json"
- publish: $(Build.ArtifactStagingDirectory)/build-info.json
  artifact: build-info
```

**Picture it like a birth certificate** for the image: name, parents, registration number.

| Part | Meaning |
|---|---|
| `bash: \|` | A small script, several lines long, written inside the YAML |
| `set -euo pipefail` | Safety: stop at the first error, stop if a variable is missing, notice errors inside pipes |
| `printf '...%s...'` | A form with empty boxes. Each `%s` is one box |
| The three values | They fill the boxes in order: image, commit, run ID |
| `\` at the end | The command continues on the next line |
| `> file` | Write into a file instead of the screen |
| `Build.ArtifactStagingDirectory` | An empty folder that Azure gives us for output files |
| `publish` | Saves the file with the run, so we can download it later |

Example result (the run ID is an example):

```json
{"image":"ghcr.io/jrthaker24/shopflow:1.0.4","gitSha":"4c7c436c4655d88edfc2b68879c8ab28a7d05bb8","buildId":"57"}
```

---

# 3. The `imageTag` parameter in the release pipeline

```yaml
parameters:
- name: imageTag
  displayName: Image tag ("latest-build" means the newest successful build)
  type: string
  default: latest-build
```

**Picture it like ordering coffee.** You can say "the usual" (`latest-build`) or name an exact drink (`1.0.4`).

| Line | Meaning |
|---|---|
| `parameters:` | Questions that Azure asks when you click **Run pipeline** |
| `name: imageTag` | The name used inside the YAML: `${{ parameters.imageTag }}` |
| `displayName` | The text a person sees above the box |
| `type: string` | The answer is text. Other types: `boolean` (tick box), `number` |
| `default: latest-build` | The answer if you type nothing |

**Purpose:** one pipeline does two jobs. Normal release: just click Run. Older version: type its number. Nobody edits YAML.

`latest-build` is **our own word**. It is not a Docker tag. A script changes it into a real version.

## What happens to the answer

```text
You type or keep "latest-build"
        |
        v
REQUESTED_TAG = your answer        BUILD_RUN_NAME = name of the newest build run (1.0.4)
        |
        v
release.sh resolve-tag
   1. Is it "latest-build"?  -> use BUILD_RUN_NAME
   2. Does it look like 1.0.5 or 1.0.5-ab12cd3?  -> if not, stop
   3. Is it really in the registry?              -> if not, stop
        |
        v
tag = 1.0.4   -> used by the Helm deploy step
```

Real results from this script:

| Answer | Result |
|---|---|
| `latest-build` | `Image tag: 1.0.4` |
| `1.0.4-4c7c436` | `Image tag: 1.0.4-4c7c436` |
| `latest` | `ERROR: 'latest' is not a tag like 1.0.5` |
| `9.9.9` | `ERROR: ghcr.io/jrthaker24/shopflow:9.9.9 not found in GHCR` |

**Say:** "We refuse the tag `latest`, because it can point to a different image tomorrow. A fixed version always gives the same result."

---

# 4. The Dockerfile, line by line

**Picture it like a restaurant.** Stage 1 is the kitchen: big, full of tools. Stage 2 is the plate for the guest: only the finished food. The guest never gets the kitchen.

## Stage 1: the kitchen

| Line | Meaning | Why |
|---|---|---|
| `# syntax=docker/dockerfile:1` | Use the newest stable version 1 of the Dockerfile rules | Same behaviour on every machine |
| `FROM maven:3.9-eclipse-temurin-21 AS build` | Start from an image with Maven and Java 21. Call this stage `build` | We need tools to compile |
| `WORKDIR /workspace` | Create this folder and work in it | |
| `COPY pom.xml .` | Copy only the shopping list of libraries | See the next line |
| `RUN mvn -B -ntp dependency:go-offline` | Download the libraries. `-B` = no questions, `-ntp` = no progress bars | **Cache:** Docker repeats this only when `pom.xml` changes. Code changes build faster |
| `COPY src ./src` | Now copy the code | It changes often, so it comes last |
| `RUN mvn -B -ntp package` | Compile, run the tests, create the JAR | A failing test stops the build, so there is no bad image |

## Stage 2: the plate

| Line | Meaning | Why |
|---|---|---|
| `FROM eclipse-temurin:21-jre-alpine-3.24` | Start again from a small Linux with only the Java runtime (JRE) | No Maven and no source code: smaller and safer |
| `ARG APP_VERSION=1.0.0` | A value we can give **while building** (`--build-arg`). `1.0.0` is the default | The pipeline sends the real tag |
| `ARG GIT_SHA=unknown` | The same for the commit ID | |
| `LABEL ...title / version / revision` | Notes attached to the image | `docker inspect` shows which code is inside |
| `RUN addgroup ... && adduser ...` | Create a normal user with the number 10001 | Do not run as root |
| `&& mkdir -p /var/log/shopflow && chown 10001:10001 ...` | Create the audit log folder and give it to that user | Otherwise the app cannot write there |
| `WORKDIR /app` | Work in `/app` | |
| `COPY --from=build /workspace/target/shopflow.jar app.jar` | Take **only the JAR** from stage 1 | This is the line that carries the food out of the kitchen |
| `ENV APP_VERSION=${APP_VERSION}` | Keep the value for **when the container runs** | `ARG` disappears after the build. The page shows this version |
| `USER 10001:10001` | From here on, be this user | A number lets Kubernetes check `runAsNonRoot` |
| `EXPOSE 8080` | A note: the app listens on 8080 | It does not open the port. The Service does that |
| `ENTRYPOINT ["java", ...]` | The command that starts the app | See below |

| Part of `ENTRYPOINT` | Meaning |
|---|---|
| `[ "..." ]` | Exec form: no shell in between. Java is process 1 and gets the stop signal, so it can finish running requests |
| `-XX:MaxRAMPercentage=75.0` | Java heap uses at most 75% of the container's memory limit |
| `-XX:+ExitOnOutOfMemoryError` | If memory runs out, stop. Kubernetes then restarts the container |
| `-jar /app/app.jar` | Run our application |

**`.dockerignore`** says `*`, `!pom.xml`, `!src`: ignore everything, except these two. A password file in the folder can never enter the image by mistake.

---

# 5. How PVC and PV connect to a Deployment, and to our StatefulSet

**Picture it like a parking space.**

| Object | Parking | Meaning |
|---|---|---|
| StorageClass | The company that builds parking spaces | How to create disks |
| PV (PersistentVolume) | The real parking space | The real disk |
| PVC (PersistentVolumeClaim) | The ticket: "I need one space" | A request for a disk |
| Pod | The car | It only knows its ticket, never the space |

## With a Deployment

**1. The PV: the real disk.** (`hostPath` is a folder on the node. Use it for learning only.)

```yaml
apiVersion: v1
kind: PersistentVolume
metadata:
  name: demo-pv
spec:
  storageClassName: manual        # must match the PVC
  capacity:
    storage: 1Gi                  # must be at least what the PVC asks for
  accessModes: [ReadWriteOnce]    # must include what the PVC asks for
  hostPath:
    path: /tmp/demo-data
```

**2. The PVC: the request.**

```yaml
apiVersion: v1
kind: PersistentVolumeClaim
metadata:
  name: demo-pvc                  # the Deployment uses this name
spec:
  storageClassName: manual        # must match the PV
  accessModes: [ReadWriteOnce]
  resources:
    requests:
      storage: 1Gi
```

**3. The Deployment: two blocks do the linking.**

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: demo-app
spec:
  replicas: 1
  selector:
    matchLabels: {app: demo-app}
  template:
    metadata:
      labels: {app: demo-app}
    spec:
      containers:
        - name: web
          image: nginx:1.29
          volumeMounts:           # BLOCK 2: where the disk appears inside the container
            - name: data          #   same name as in BLOCK 1
              mountPath: /data
      volumes:                    # BLOCK 1: which disk this pod uses
        - name: data              #   a nickname, only inside this pod
          persistentVolumeClaim:
            claimName: demo-pvc   #   the name of the PVC
```

```text
volumeMounts.name: data  ->  volumes.name: data  ->  claimName: demo-pvc  ->  PVC  ->  PV  ->  disk
```

- The Deployment **never names the PV**. Kubernetes joins PVC and PV by storage class, size and access mode. After that, both show `Bound`.
- With a StorageClass that creates disks (like on AKS), you **do not write the PV**. Kubernetes creates it from the PVC.

## Why not a Deployment for ShopFlow?

A Deployment has one `claimName`, so **all pods share one PVC**. An Azure disk is `ReadWriteOnce`: only one node can use it. A pod on a second node waits forever. We want one audit log per pod, so we use a StatefulSet.

## In our StatefulSet

There is no PVC file and no `claimName`. The StatefulSet has a **template for tickets** and prints one ticket per pod.

```yaml
# storage-class.yaml: created by the chart on AKS
kind: StorageClass
metadata:
  name: shopflow-shopflow-blue-audit-sc
provisioner: disk.csi.azure.com             # who creates the disk
reclaimPolicy: Retain                       # keep the disk if the PVC is deleted
volumeBindingMode: WaitForFirstConsumer     # create the disk where the pod runs
---
# statefulset.yaml
spec:
  template:
    spec:
      containers:
        - name: shopflow
          volumeMounts:
            - name: audit-logs              # (A) same name as (B)
              mountPath: /var/log/shopflow
  volumeClaimTemplates:
    - metadata:
        name: audit-logs                    # (B)
      spec:
        accessModes: [ReadWriteOnce]
        storageClassName: shopflow-shopflow-blue-audit-sc   # (C) points to the StorageClass
        resources:
          requests:
            storage: 1Gi
```

The real chain in our cluster:

```text
Pod shopflow-blue-0
  -> volumeMounts "audit-logs"  at /var/log/shopflow
  -> PVC  audit-logs-shopflow-blue-0            (template name + pod name)
  -> StorageClass  shopflow-shopflow-blue-audit-sc
  -> PV   pvc-989f34da-f8d4-487c-9727-ca95b4d18029     (created automatically)
  -> one Azure disk
```

| | Deployment | Our StatefulSet |
|---|---|---|
| Who writes the PVC | You | The StatefulSet, one per pod |
| Where is the link | `volumes` + `claimName` | `volumeClaimTemplates` |
| Number of disks | One, shared | One for each pod |
| Pod restarts | Same shared disk | The same pod name gets the same disk |

Show it live:

```bash
kubectl get pvc,pv -n shopflow
```

```bash
kubectl describe pvc audit-logs-shopflow-blue-0 -n shopflow
```

---

# 6. Likely questions and short answers

| Question | Short answer |
|---|---|
| Difference between `helm upgrade` and `helm rollback`? | Upgrade applies new settings. Rollback applies the settings of an old revision again. Both create a new revision |
| Does rollback bring back old data? | No. It changes Kubernetes objects only. Data on the disks stays as it is |
| Where does Helm keep the history? | In Secrets inside the release's namespace |
| Why does a ConfigMap change restart the pods? | The pod has a checksum of the ConfigMap as an annotation. New checksum = changed pod template = restart |
| Which value wins? | `--set`, then the last `-f` file, then the chart's `values.yaml` |
| Turning autoscaling on again: any danger? | Yes. When `replicas` is removed, Kubernetes can go to 1 pod for a short time, until the HPA raises it to the minimum |
| Why did 1.0.0 fail? | It was built on an ARM Mac. AKS nodes are `amd64`. The pipeline fixes this with `--platform linux/amd64` |
| How would you do this in production? | Not by hand. The release pipeline deploys to the inactive colour, tests it, and a second pipeline moves the traffic |
