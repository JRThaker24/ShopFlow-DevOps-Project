# ShopFlow

ShopFlow is a small online shop, built to show how a real team **builds, ships and runs** an application with DevOps tools.

The shop is simple on purpose. The interesting part is everything around it: automatic pipelines, two copies of the shop (blue and green), autoscaling, a maintenance mode, and logs that survive a restart.

**Java 21 · Spring Boot 4 · Docker · Kubernetes (AKS) · Helm · Traefik · Azure DevOps**

![ShopFlow architecture: pipelines build and release the shop to blue and green slots on AKS](docs/images/architecture.png)

## Contents

- [What you can do in the shop](#what-you-can-do-in-the-shop)
- [Special features](#special-features)
- [How a request reaches the shop](#how-a-request-reaches-the-shop)
- [How a new version goes live](#how-a-new-version-goes-live)
- [Autoscaling](#autoscaling)
- [Maintenance mode](#maintenance-mode)
- [Logs and storage](#logs-and-storage)
- [Monitoring](#monitoring)
- [Changing settings](#changing-settings)
- [Run it on your computer](#run-it-on-your-computer)
- [Run it on kind with Helm](#run-it-on-kind-with-helm)
- [Run it on Azure (AKS)](#run-it-on-azure-aks)
- [What is in this repository](#what-is-in-this-repository)
- [What is not built yet](#what-is-not-built-yet)

## What you can do in the shop

Sign in, browse **Electronics, Grocery and Clothing**, add products to a cart, check out, pay (pretend payment), and follow the order until it is delivered.

| Sign in | Shop |
|---|---|
| ![Sign-in page](docs/images/login.jpg) | ![Electronics page with product cards](docs/images/home.jpg) |
| **Cart** | **Order** |
| ![Cart with two products](docs/images/cart.jpg) | ![Paid order with status](docs/images/order.jpg) |
| **Unknown category: 404** | **Maintenance mode** |
| ![404 page for /books](docs/images/not-found.jpg) | ![Maintenance page](docs/images/maintenance.jpg) |

This is a demo: **any user name and any password work**. The password is never checked or saved, so do not type a real one.

Product photos are from Wikimedia Commons. The photographers and licences are listed on the **Photo credits** page of the shop.

## Special features

| Feature | What it means |
|---|---|
| **Blue-green releases** | Two copies of the shop. A new version goes to the copy nobody is using |
| **Automatic switch back** | If the public address fails right after a switch, the pipeline returns to the old copy |
| **Autoscaling (HPA)** | More pods when the CPU is busy, from 2 up to 5 |
| **Maintenance mode** | One setting shows a friendly "back soon" page |
| **Clean 404 page** | An unknown category, such as `/books`, shows a 404 page |
| **Logs that stay** | Each pod writes shopping events to its own disk |
| **Health checks** | Kubernetes restarts a broken pod and sends no visitors to a pod that is not ready |
| **Safer containers** | Not the root user, read-only file system, no extra Linux permissions |
| **Tests** | The build runs the automated tests before it makes an image |

### Health checks and metrics

| Address | Used for |
|---|---|
| `/shopflow/isalive` | Is the application alive? (startup and liveness probes) |
| `/shopflow/health` | Can this pod take visitors? (readiness probe) |
| `/actuator/health`, `/actuator/prometheus` | Health and metrics. In Kubernetes they are on port 8081, which visitors cannot reach |

## How a request reaches the shop

```text
Your browser
   |
   v
Azure load balancer        has the public IP address
   |
   v
Traefik                    reads the Ingress rule: which colour is live?
   |
   v
Service shopflow-blue      one fixed address for all blue pods
   |
   v
Pod shopflow-blue-0 or -1  runs the shop
```

- **Traefik** is the ingress controller: the program that receives visitors and sends them on.
- **Sticky cookie:** the cart is kept in the memory of one pod, so Traefik gives your browser a cookie that brings you back to the same pod.

## How a new version goes live

Imagine a restaurant with two kitchens, **Blue** and **Green**. Guests eat from one. The new menu is cooked and tasted in the other. Only then does the sign at the door turn.

| Pipeline | File | What it does |
|---|---|---|
| `shopflow-build` | `azure-pipelines.yml` | Compile, test, package, build the Docker image, push it to GHCR (GitHub's image store) |
| `shopflow-release` | `pipelines/release.yml` | Install the image on the **idle** colour, check it, test it. Visitors see no change |
| `switch-ingress-latest-deployment` | `pipelines/switch-ingress-latest-deployment.yml` | Send visitors to the newest approved colour |
| `switch-ingress-blue-deployment` | `pipelines/switch-ingress-blue-deployment.yml` | Send visitors to blue |
| `switch-ingress-green-deployment` | `pipelines/switch-ingress-green-deployment.yml` | Send visitors to green |

All pipelines are started by hand.

```text
BUILD      compile -> test -> package -> docker build and push   (image 1.0.N)

RELEASE    is this AKS? -> choose the version -> get the Helm chart
           -> find the idle colour -> helm upgrade --install
           -> check pods, disks and restarts -> smoke test
           -> mark the colour as "approved"

SWITCH     is it approved and healthy? -> test it -> move the Ingress
           -> test the public address -> if it fails, move back
```

A **smoke test** opens the shop like a visitor and checks that the right version answers.

The first release goes to blue. After that, each release goes to the colour that is not live.

## Autoscaling

The **HorizontalPodAutoscaler (HPA)** watches the CPU and changes the number of pods.

| Setting on AKS | Value |
|---|---|
| Fewest pods | 2 |
| Most pods | 5 |
| Target CPU | 60% of the CPU each pod asks for (250m, a quarter of one core) |

A new pod gets its own disk. When the number of pods goes down, the disk is kept.

## Maintenance mode

When it is on, shop pages answer **503** with the "back soon" page. The health addresses still answer 200, so Kubernetes does not restart the pods.

### How the setting travels

```text
app.maintenanceEnabled: true                  (Helm value)
   -> ConfigMap: SHOPFLOW_MAINTENANCE_ENABLED="true"
   -> the pod template gets a new checksum of the ConfigMap
   -> Kubernetes restarts the pods, one at a time
   -> each new pod reads the ConfigMap as environment variables
   -> the shop shows the maintenance page
```

A running pod reads these variables **only when it starts**. Editing the ConfigMap by hand changes nothing until the pod restarts. `helm upgrade` handles this, because the checksum changes.

### Turn it on and off for the live colour

```bash
COLOUR=$(kubectl get ingress shopflow -n shopflow -o jsonpath='{.metadata.annotations.shopflow\.io/active-slot}')
```

```bash
helm upgrade "shopflow-$COLOUR" oci://ghcr.io/jrthaker24/charts/shopflow-test-helm-chart --version 0.4.0 -n shopflow --reuse-values --set app.maintenanceEnabled=true --wait
```

To turn it off, run the same command with `false`.

- `--reuse-values` keeps the image version and colour. Do not leave it out.
- It takes a few minutes. While pods restart, some visitors see the shop and some see the maintenance page.
- Restarting pods **empties all carts**.
- Do **not** set it in `values-aks.yaml` and run the release pipeline. The smoke test expects the shop, so the release fails.

## Logs and storage

The shop writes logs as JSON (one line of structured text per event) in two places.

| Where | What is in it | How long it stays |
|---|---|---|
| Screen output (stdout) | All application logs | As long as Kubernetes keeps the pod's logs |
| `/var/log/shopflow/audit.log` | Shopping events only | On the pod's own disk |

```text
StatefulSet -> volumeClaimTemplates -> one PVC per pod -> StorageClass -> one Azure Disk
```

- A **StatefulSet** gives pods fixed names (`shopflow-blue-0`). The name alone does not save any file.
- A **PVC** (persistent volume claim) is the pod's request for a disk. It is what keeps the file.
- A **StorageClass** says what kind of disk to make. On AKS the chart creates one: Azure Disk (`StandardSSD_LRS`) with `reclaimPolicy: Retain`, so the disk is not deleted together with its claim.
- A deleted pod comes back with the same name and gets the **same disk**.
- The audit file starts a new file at 20 MB or each day. Old files are compressed and removed after 14 days.
- `helm uninstall` keeps the disks. They cost money until you delete them.

```bash
kubectl logs -n shopflow shopflow-blue-0 | grep eventType
```

```bash
kubectl exec -n shopflow shopflow-blue-0 -- tail -n 5 /var/log/shopflow/audit.log
```

An example line (demo data):

```json
{"timestamp":"2026-12-27T19:11:37.922Z","level":"INFO","service":"shopflow","applicationVersion":"1.0.4","eventType":"ADD_TO_CART","userName":"asha","category":"ELECTRONICS","productId":"ELEC-101","quantity":1,"message":"Product added to shopping cart"}
```

(Some fields are left out here to keep the line short.)

## Monitoring

Free, open-source tools show how the cluster and the shop are doing.

| Tool | Job |
|---|---|
| **Prometheus** | Collects numbers: CPU, memory, requests, errors, disk use |
| **Loki** and **Alloy** | Alloy reads the pods' log lines, Loki stores them for 7 days |
| **Grafana** | Shows both as dashboards |
| **Alertmanager** | Can send an email when something is wrong |

![ShopFlow dashboard in Grafana](docs/images/grafana-overview.jpg)

Dashboards, 10 alerts and all settings are in `monitoring/`. Install it in about 45 minutes with the
[monitoring guide](docs/monitoring/MONITORING_SETUP_GUIDE.md). It explains everything from zero.

## Changing settings

The release pipeline uses the chart's `values.yaml` first, then **`values-aks.yaml` in the root of this repository**, then a few values of its own. Later ones win.

| You want to change | In `values-aks.yaml` |
|---|---|
| Fewest and most pods | `autoscaling.minReplicas`, `autoscaling.maxReplicas` |
| CPU target | `autoscaling.targetCPUUtilizationPercentage` |
| CPU and memory per pod | `resources` |
| An extra environment variable | `app.extraConfig` |

Then: **commit, push, run the release pipeline, run a switch pipeline.** A release changes only the idle colour, so visitors see the change after the switch.

- `replicaCount` has no effect on AKS, because autoscaling is on.
- The pipeline sets `image.repository`, `image.tag`, `app.deploymentColor` and `ingress.enabled` itself.
- Disk settings (`storage`) and `podManagementPolicy` cannot be changed on a colour that is already installed.
- `shopflow-test-helm-chart/values-aks.yaml` is an older copy. The pipeline does not read it.

The pipeline downloads the chart from GHCR. If you change the chart folder, raise `version` in `Chart.yaml`, publish the chart, and set the new `chartVersion` in `pipelines/variables.yml`.

## Run it on your computer

You need Java 21 and Maven.

```bash
mvn verify
```

```bash
AUDIT_LOG_PATH=logs/audit.log mvn spring-boot:run
```

Open http://localhost:8080.

With Docker instead:

```bash
docker build --build-arg APP_VERSION=1.0.0 -t ghcr.io/jrthaker24/shopflow:1.0.0 .
```

```bash
docker run --rm -p 8080:8080 --tmpfs /var/log/shopflow:uid=10001,gid=10001 ghcr.io/jrthaker24/shopflow:1.0.0
```

More steps: [docs/LOCAL_TESTING.md](docs/LOCAL_TESTING.md).

## Run it on kind with Helm

[kind](https://kind.sigs.k8s.io/) runs a small Kubernetes cluster inside Docker. You also need `kubectl` and Helm. Build the Docker image first (see above).

**1. Make a cluster and copy the image into it**

```bash
kind create cluster --name shopflow-demo
```

```bash
kind load docker-image ghcr.io/jrthaker24/shopflow:1.0.0 --name shopflow-demo
```

**2. Install Traefik**

```bash
helm repo add traefik https://traefik.github.io/charts
```

```bash
helm install traefik traefik/traefik --version 43.4.0 -n traefik --create-namespace --set service.spec.type=ClusterIP --wait
```

**3. Install ShopFlow** (about 2 minutes, because the startup check waits 60 seconds)

```bash
helm install shopflow ./shopflow-test-helm-chart -f ./shopflow-test-helm-chart/values-local.yaml -n shopflow --create-namespace --wait --timeout 6m
```

```bash
kubectl get pods,pvc,svc,ingress -n shopflow
```

**4. Open it.** Add this line to your hosts file once (on Mac and Linux, `/etc/hosts`):

```text
127.0.0.1 shopflow.local
```

```bash
kubectl port-forward -n traefik svc/traefik 8088:80
```

Open http://shopflow.local:8088.

**5. Clean up** (this also deletes the logs in this cluster)

```bash
kind delete cluster --name shopflow-demo
```

## Run it on Azure (AKS)

**This costs money** and puts the shop on the public internet. Stop or delete the cluster when you are not using it.

### What you need

| Item | Details |
|---|---|
| AKS cluster | Kubernetes 1.32 or newer |
| Traefik | Installed with a public load balancer |
| DNS name | For the public IP. Put it in `pipelines/variables.yml` (`publicHost`, `publicUrl`) |
| Agent | Pool `shopflow-agent-pool`, agent `agent-1`, with JDK 21, Maven, Docker, `kubectl`, Helm and `curl` |
| Service connections | `ghcr-pull` (Docker registry) and `aks-shopflow` (Kubernetes) |
| Environment | `shopflow-live`, where you can add a manual approval |

### With the pipelines (the normal way)

1. Run `shopflow-build`.
2. Run `shopflow-release`. Keep `latest-build`, or type a version.
3. Run `switch-ingress-latest-deployment`.
4. Open your DNS name with `http://`.

### By hand with Helm

The release pipeline does this for you. To do it yourself, AKS needs a secret to download a private image. `read -s` keeps your GitHub token out of the screen and the command history:

```bash
kubectl create namespace shopflow
```

```bash
read -s GHCR_TOKEN
```

```bash
kubectl create secret docker-registry ghcr-pull-secret -n shopflow --docker-server=ghcr.io --docker-username=<github-user> --docker-password="$GHCR_TOKEN"
```

```bash
unset GHCR_TOKEN
```

```bash
helm upgrade --install shopflow-blue oci://ghcr.io/jrthaker24/charts/shopflow-test-helm-chart --version 0.4.0 -n shopflow -f values-aks.yaml --set-string image.tag=<version> --set-string app.deploymentColor=blue --wait
```

If the chart is private, run `helm registry login ghcr.io` first. No Ingress is created this way; use `kubectl port-forward -n shopflow svc/shopflow-blue 8080:80`. If you use your own registry, also set `image.repository`.

## What is in this repository

| Path | Content |
|---|---|
| `src/` | The Java application and its tests |
| `Dockerfile` | How the image is built |
| `azure-pipelines.yml` | Build pipeline |
| `pipelines/` | Release and switch pipelines, and their shell scripts |
| `values-aks.yaml` | AKS settings used by the release pipeline |
| `shopflow-test-helm-chart/` | The Helm chart |
| `monitoring/` | Settings, dashboards and alerts for Prometheus, Grafana, Loki and Alloy |
| `docs/` | Longer explanations |

Read more:

- [Pipelines explained](docs/pipelines-docs/PHASE3_PIPELINES_EXPLAINED.md)
- [Shell scripts, from zero](docs/pipelines-docs/SHELL_SCRIPTS_EXPLAINED.md)
- [Helm chart explained](docs/helm/HELM_CHART_EXPLAINED.md)
- [Monitoring, from zero](docs/monitoring/MONITORING_SETUP_GUIDE.md)

## What is not built yet

- A rollback pipeline and a maintenance pipeline
- Image security scan (Trivy)

Limits of this demo: no database (carts and orders are lost when pods restart), plain HTTP without a certificate, and a pretend login. A real shop needs all three fixed.
