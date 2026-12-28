# ShopFlow monitoring: from zero to dashboards

This guide installs a complete, free monitoring stack on AKS. You need no monitoring knowledge.
Plan about 45 minutes: 10 to read, 20 to install, 15 to explore.

![ShopFlow overview dashboard](../images/grafana-overview.jpg)

- [Part 1: The ideas](#part-1-the-ideas)
- [Part 2: Before you start](#part-2-before-you-start)
- [Part 3: Install, step by step](#part-3-install-step-by-step)
- [Part 4: Read the dashboards](#part-4-read-the-dashboards)
- [Part 5: Search the logs](#part-5-search-the-logs)
- [Part 6: Alerts](#part-6-alerts)
- [Part 7: When something does not work](#part-7-when-something-does-not-work)
- [Part 8: Change, stop or remove it](#part-8-change-stop-or-remove-it)
- [Part 9: Interview answers](#part-9-interview-answers)
- [What was tested](#what-was-tested)

---

## Part 1: The ideas

Think of a hospital. The patients are your pods and nodes.

| In the hospital | In our cluster | What it does |
|---|---|---|
| Temperature, pulse | **Metrics** | Numbers over time: CPU 20%, 5 requests per second |
| What the patient says | **Logs** | Lines of text: "Order created", "Error: ..." |
| Nurse who measures every 30 seconds and writes it down | **Prometheus** | Collects metrics and stores them |
| Thermometer on each bed | **node-exporter** | Gives the numbers of one node: CPU, memory, disk, network |
| Reception list: who is here, in which state | **kube-state-metrics** | Gives the state of Kubernetes objects: pods, StatefulSets, PVCs, HPA |
| Porter who carries the notes to the archive | **Alloy** | Reads the log files on each node and sends them away |
| Archive | **Loki** | Stores the logs so you can search them |
| Screen on the wall | **Grafana** | Shows metrics and logs as dashboards |
| Pager of the doctor | **Alertmanager** | Sends alerts by email |

```text
  ShopFlow pods (Blue, Green)
    |                    |
    | numbers            | log lines (stdout)
    | /actuator/prometheus on port 8081
    v                    v
 Prometheus            Alloy (one pod on every node)
    |      \             |
    |       \ alerts     v
    |        \          Loki
    |         v          |
    |     Alertmanager ---> email
    v                    v
         G r a f a n a   <--- you, in the browser
```

**Prometheus pulls, Alloy pushes.** Prometheus visits every pod and asks "what are your numbers?".
So if a pod does not answer, Prometheus knows it is down. Alloy works the other way: it sends each new log line to Loki.

**Metrics or logs?** Metrics tell you *that* something is wrong ("5% of requests fail").
Logs tell you *why* ("payment failed for order ORD-1234"). Start with metrics, then open the logs.

**Why Helm charts?** Writing all this by hand would be thousands of lines. Three free community charts do it for us:

| Chart | Version | Installs |
|---|---|---|
| `prometheus-community/kube-prometheus-stack` | 96.11.0 | Prometheus, Grafana, Alertmanager, node-exporter, kube-state-metrics |
| `grafana-community/loki` | 22.8.0 | Loki |
| `grafana/alloy` | 1.17.0 | Alloy |

> Many tutorials use `grafana/loki`. Since March 2026 that chart is only for the paid product.
> The free chart moved to `grafana-community`. Old tutorials also use **Promtail**. Alloy replaced it.

### The files

```text
monitoring/
  kube-prometheus-stack-values.yaml   settings for Prometheus, Grafana, Alertmanager
  loki-values.yaml                    settings for Loki
  alloy-values.yaml                   settings for Alloy (which logs, which labels)
  alertmanager-email-values.yaml      optional: send alerts by email
  shopflow/
    servicemonitor.yaml               tells Prometheus where the ShopFlow pods are
    alerts.yaml                       10 alerts
    shopflow-overview.json            dashboard: health, traffic, pods, Java, storage
    shopflow-logs.json                dashboard: shopping events and log search
    kustomization.yaml                applies this folder with one command
```

Every setting has a comment in the file.

---

## Part 2: Before you start

**Cost.** The stack runs on the two nodes you already have. It creates two new 8 GB disks (Azure "E2" Standard SSD).
The public price in Central India on 28 December 2026 was US$0.66 (about ₹61) per disk per month, so about **US$1.32 (₹123) per month** in total, before tax.
Reads and writes add a very small amount. Check your own price in the Azure pricing calculator.

**Space.** The stack reserves about 0.7 CPU and 2 GB of memory. On 28 December your two nodes had about 70% of the CPU and 90% of the memory free.

**Access.** You open Grafana in the browser with the public IP of Traefik: `http://<public IP>/`. The shop keeps its own address.
Both use the same IP, so this costs nothing extra.

> **Only for a short demo.** This is plain HTTP, so someone on the same network could read your password, and anyone on the internet can see the login page.
> Use the random password from step 2, never one of your own. For real work you would use HTTPS and a company login.

Run all commands from the project folder. First, check that you are talking to the right cluster:

```bash
kubectl config current-context
```

You should see `shopflow-k8-cluster`. If not, stop and switch first.

---

## Part 3: Install, step by step

### Step 1: Add the chart shops (1 minute)

A Helm repository is like an app store. These commands add three of them to your laptop. Nothing is installed yet.

```bash
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
```

```bash
helm repo add grafana https://grafana.github.io/helm-charts
```

```bash
helm repo add grafana-community https://grafana-community.github.io/helm-charts
```

```bash
helm repo update
```

### Step 2: Create a namespace and the Grafana password (1 minute)

A separate namespace keeps monitoring away from ShopFlow.

```bash
kubectl create namespace monitoring
```

Now create the login. `openssl rand` makes a random password, and it goes straight into a Kubernetes Secret. So it is in no file and not on your screen.

```bash
kubectl -n monitoring create secret generic grafana-admin --from-literal=admin-user=admin --from-literal=admin-password="$(openssl rand -base64 18)"
```

### Step 3: Install Prometheus, Grafana and Alertmanager (3 to 6 minutes)

**This is the first step that creates a paid disk.**

```bash
helm install monitoring prometheus-community/kube-prometheus-stack --version 96.11.0 -n monitoring -f monitoring/kube-prometheus-stack-values.yaml --wait --timeout 10m
```

| Part | Meaning |
|---|---|
| `monitoring` | The name of this installation. The pods get names like `monitoring-grafana-...` |
| `--version 96.11.0` | Always the same version, so you get what was tested |
| `-n monitoring` | Install in this namespace |
| `-f ...values.yaml` | Our settings on top of the chart's defaults |
| `--wait --timeout 10m` | Come back when everything is ready, or stop after 10 minutes |

Check it:

```bash
kubectl -n monitoring get pods
```

You should see these, all `Running`: alertmanager, grafana, operator, kube-state-metrics, prometheus, and one node-exporter per node.

### Step 4: Open Grafana (2 minutes)

Copy the password to your clipboard (macOS). It does not appear on the screen:

```bash
kubectl -n monitoring get secret grafana-admin -o jsonpath='{.data.admin-password}' | base64 -d | pbcopy
```

Show the address of Grafana, then open it in the browser:

```bash
echo "http://$(kubectl -n traefik get svc traefik -o jsonpath='{.status.loadBalancer.ingress[0].ip}')/"
```

The user is `admin`. Paste the password. Before a presentation, sign in **before** you share your screen.

**Why does the IP open Grafana and not the shop?** Traefik reads the address you typed. The shop's rule says "only for the shop's host name".
Grafana's rule has no host name, so it gets everything that no other rule wants.

**Plan B, if the address does not open:** use a private tunnel. Leave this terminal open and go to <http://localhost:3000>:

```bash
kubectl -n monitoring port-forward svc/monitoring-grafana 3000:80
```

Go to **Dashboards → Kubernetes → Kubernetes / Views / Global**. You already see the whole cluster.

![Cluster dashboard](../images/grafana-cluster.jpg)

### Step 5: Install Loki, the log archive (2 to 3 minutes)

This creates the second disk.

```bash
helm install loki grafana-community/loki --version 22.8.0 -n monitoring -f monitoring/loki-values.yaml --wait --timeout 10m
```

### Step 6: Install Alloy, the log collector (1 to 2 minutes)

```bash
helm install alloy grafana/alloy --version 1.17.0 -n monitoring -f monitoring/alloy-values.yaml --wait --timeout 5m
```

Alloy is a **DaemonSet**: Kubernetes runs one copy on every node. Check that you have one per node:

```bash
kubectl -n monitoring get pods -l app.kubernetes.io/name=alloy -o wide
```

### Step 7: Connect ShopFlow (1 minute)

```bash
kubectl apply -k monitoring/shopflow
```

`-k` means "build everything in this folder and apply it". It creates three things:

| Created | What it does |
|---|---|
| ServiceMonitor | Tells Prometheus to read every ShopFlow pod, Blue and Green, every 15 seconds |
| PrometheusRule | The 10 alerts |
| ConfigMap | The two ShopFlow dashboards. Grafana finds them by their label and loads them |

New pods and new releases are found automatically. The release and switch pipelines need no change.

### Step 8: Make some traffic (3 minutes)

Empty graphs are boring. Read the shop's address from the Ingress:

```bash
SHOP="http://$(kubectl -n shopflow get ingress shopflow -o jsonpath='{.spec.rules[0].host}')"; echo "$SHOP"
```

Open that address in your browser, sign in with any name, and buy something. Then run this in the same terminal. It opens product pages for about 2 minutes:

```bash
for i in $(seq 1 200); do curl -s -o /dev/null -H 'Cookie: shopflow_user=asha' "$SHOP/products/ELEC-101"; sleep 0.5; done
```

In Grafana, open **Dashboards → ShopFlow → ShopFlow overview**. New numbers need about one minute to appear.

**Your monitoring stack is complete.** The next parts show you how to use it.

---

## Part 4: Read the dashboards

Grafana has three folders:

| Folder | What is inside |
|---|---|
| **ShopFlow** | Our two dashboards. Start here |
| **Kubernetes** | Four popular community dashboards: Global, Namespaces, Nodes, Pods |
| **Built-in** | Dashboards of the chart: more detail about pods, network, disks, CoreDNS, Prometheus itself. The Multi-Cluster one is only for companies with many clusters |

Which dashboard answers which question?

| Question | Where to look |
|---|---|
| Which colour do users get now? | ShopFlow overview → Live slot |
| Is a node ready? How much can it give to pods? | ShopFlow overview → Cluster nodes |
| CPU, memory, disk and network of a node | Kubernetes / Views / Nodes |
| CPU, memory and network of a pod or container | ShopFlow overview, or Kubernetes / Views / Pods |
| Restarts, readiness, version of each pod | ShopFlow overview → Pods |
| Requests and limits | Built-in → Kubernetes / Compute Resources / Pod |
| Wanted and ready pods, HPA limits | ShopFlow overview → StatefulSets |
| Which pod uses which PVC, and how full is it? | ShopFlow overview → Storage. For history: Built-in → Kubernetes / Persistent Volumes |
| Requests, 4xx and 5xx, page speed | ShopFlow overview → Traffic |
| Java heap, threads, garbage collection | ShopFlow overview → Java (JVM) |
| Logins, carts, orders | ShopFlow overview → Shopping |

Three things that help you read them:

- **Hover over the small "i"** next to a panel title. It explains the panel in one sentence.
- **p95 = 200 ms** means: 95 of 100 requests were faster than 200 ms. An average can hide slow pages, p95 does not.
- **Kubernetes calls the health pages every few seconds.** ShopFlow's panels leave these calls out, because they are most of the requests and would hide real errors.

Want to try a query yourself? Open **Explore**, choose **Prometheus**, switch to **Code**, and type:

```promql
sum by (slot) (rate(http_server_requests_seconds_count{job="shopflow"}[5m]))
```

Read it from the inside: take the request counter, calculate the speed per second over 5 minutes (`rate`), and add it up for each slot (`sum by`).

---

## Part 5: Search the logs

![ShopFlow logs dashboard](../images/grafana-logs.jpg)

Open **Dashboards → ShopFlow → ShopFlow logs**. Use the boxes at the top: slot, pod, level, event, customer ID and free text.

You can also write the search yourself: **Explore → Loki → Code**.

| I want to see | Query |
|---|---|
| All ShopFlow logs | `{app="shopflow"}` |
| One pod | `{pod="shopflow-blue-0"}` |
| Only Green | `{app="shopflow", slot="green"}` |
| Products added to a cart | `{app="shopflow"} \| json \| eventType="ADD_TO_CART"` |
| Orders | `{app="shopflow"} \| json \| eventType="ORDER_CREATED"` |
| Errors | `{app="shopflow", level="ERROR"}` |
| One customer | `{app="shopflow"} \| json \| customerId="demo-customer-a2d5dc83"` |
| One version | `{app="shopflow"} \| json \| applicationVersion="1.0.4"` |
| Logs of Kubernetes itself | `{namespace="kube-system"}` |

**How a query works.** The part in `{ }` chooses labels. It is fast, because Loki sorts logs by label.
`| json` opens the JSON line, and the last part filters on a field inside it.

**Why is the customer ID not a label?** Loki makes a separate group of files for every label value. A few slots and pods are fine.
Thousands of customers would create thousands of tiny groups and make Loki slow. So IDs stay inside the line.

### Four places where logs live

| Place | How to read it | When is it gone? |
|---|---|---|
| Container log (stdout) | `kubectl logs shopflow-blue-0 -n shopflow` | When the pod is deleted |
| Audit file on the pod's PVC | `kubectl exec` and `/var/log/shopflow/audit.log` | When the PVC and its disk are deleted. Each pod has its own file |
| Loki | Grafana | After 7 days |
| Alloy | It stores nothing, it only carries | - |

Alloy reads **only stdout**. ShopFlow writes the same events to stdout and to the audit file, so reading both would show every event twice.
If you ever need a file that is not in stdout, Alloy must run where it can see that file (for example as a sidecar in the pod, with the PVC mounted) and read it with `loki.source.file`.

---

## Part 6: Alerts

Prometheus checks every rule again and again. When a rule finds a problem, the alert is first **pending**.
If the problem stays long enough, it is **firing**, and Alertmanager decides who gets a message.

| Alert | Fires when | For |
|---|---|---|
| ShopFlowUnavailable | The live slot has no ready pod | 2 min |
| ShopFlowHighErrorRate | More than 5% of requests end with 5xx | 5 min |
| ShopFlowHighLatency | p95 is above 1 second | 5 min |
| ShopFlowPodNotReady | A pod is not ready | 5 min |
| ShopFlowPodRestartingOften | More than 2 restarts in 15 minutes | - |
| ShopFlowPodHighCPU | Above 80% of the CPU limit | 10 min |
| ShopFlowPodHighMemory | Above 85% of the memory limit | 10 min |
| NodeHighCPU | Above 80% | 10 min |
| NodeHighMemory | Above 85% | 10 min |
| PVCAlmostFull | Any PVC is more than 85% full | 10 min |

The chart adds many more alerts for Kubernetes itself. Two are special: **Watchdog** always fires, to prove that alerting works, and **InfoInhibitor** only silences other alerts. Both are normal.

> Maintenance mode answers with 503, so ShopFlowHighErrorRate fires during maintenance. That is correct: users really get no shop.

See the alerts in Grafana: **Alerting → Alert rules**.

### Send a test alert

This creates a fake alert. It does not touch ShopFlow and disappears by itself after about 5 minutes.

```bash
kubectl -n monitoring exec alertmanager-monitoring-kube-prometheus-alertmanager-0 -c alertmanager -- amtool alert add TestAlert project=shopflow severity=warning --annotation='summary="This is only a test"' --alertmanager.url=http://localhost:9093
```

List what Alertmanager has now:

```bash
kubectl -n monitoring exec alertmanager-monitoring-kube-prometheus-alertmanager-0 -c alertmanager -- amtool alert --alertmanager.url=http://localhost:9093
```

### Optional: get alerts by email (10 minutes)

Until now Alertmanager sends nothing. This example uses a **personal** Gmail account.
For a company mailbox, ask your IT team which mail server and account you may use.

1. In your Google account, turn on 2-Step Verification and create an **App password**. It is a separate password for one app. Never use your normal password here.

2. Store it in a Secret. The command waits, you paste the app password without spaces and press Enter. You see nothing while you paste, and it is not saved in your terminal history:

```bash
read -rs PW && printf %s "$PW" | kubectl -n monitoring create secret generic alertmanager-smtp --from-file=password=/dev/stdin; unset PW
```

3. Put your address in a variable (change it first):

```bash
MAIL="your.name@gmail.com"
```

4. Update the installation. The second `-f` adds the email settings:

```bash
helm upgrade monitoring prometheus-community/kube-prometheus-stack --version 96.11.0 -n monitoring -f monitoring/kube-prometheus-stack-values.yaml -f monitoring/alertmanager-email-values.yaml --set alertmanager.config.global.smtp_from="$MAIL" --set alertmanager.config.global.smtp_auth_username="$MAIL" --set 'alertmanager.config.receivers[1].email_configs[0].to'="$MAIL"
```

5. Wait one minute, then send the test alert from above. The email comes after about 30 seconds.

Only the alerts in `monitoring/shopflow/alerts.yaml` are sent, because they have the label `project: shopflow`. So your mailbox stays quiet.

---

## Part 7: When something does not work

| What you see | Reason and fix |
|---|---|
| Pod stays `Pending` | Run `kubectl -n monitoring describe pod <name>` and read the last lines. Often the disk is still being created. Wait 2 minutes |
| `cannot re-use a name that is still in use` | It is already installed. Use `helm upgrade` instead of `helm install` |
| Install stopped after the timeout | Look at the pods first. When you know the reason, run the same command with `helm upgrade --install` |
| The public IP shows `404 page not found` | Run `kubectl -n monitoring get ingress`. You should see `monitoring-grafana` with class `traefik`. Nothing there? Run step 3 again with `helm upgrade` instead of `helm install` |
| `localhost:3000` does not open | The tunnel closed. Run the port-forward command again. It also closes when the Grafana pod restarts |
| ShopFlow panels are empty | Did you run step 7? Wait one minute. Then type `up{job="shopflow"}` in Explore. `1` = Prometheus reads the pod, `0` = it cannot, nothing = it does not know the pod |
| "No traffic" | Nobody opened the shop in the last minutes. Run step 8 |
| No logs | Run `kubectl -n monitoring logs ds/alloy -c alloy --tail=20` and look for `level=error` |
| Loki logs show `memberlist` errors in its first seconds | Normal. Loki looks for other Loki pods and there is only one. It needs about 40 seconds to become ready |
| No email | Run `kubectl -n monitoring logs alertmanager-monitoring-kube-prometheus-alertmanager-0 -c alertmanager --tail=20`. `Username and Password not accepted` = wrong app password |
| My change in a dashboard is gone | These dashboards come from files. Use **Save as** to make your own copy, then export it as JSON and put it in `monitoring/shopflow/`. Grafana has no disk, so a copy that is only in Grafana is lost when its pod restarts |

---

## Part 8: Change, stop or remove it

**Change a setting:** edit the values file, then run the same command as in the install step, with `helm upgrade` instead of `helm install`. If you use email, always give both `-f` files and the three `--set` parts, or email is switched off again.

**Change an alert or a dashboard:** edit the file, then run step 7 again.

**Close the public address:** in `monitoring/kube-prometheus-stack-values.yaml`, under `grafana` → `ingress`, set `enabled: false`. Then run step 3 again with `helm upgrade` instead of `helm install`.

**Go back:** see the versions, then return to one of them:

```bash
helm history monitoring -n monitoring
```

```bash
helm rollback monitoring 1 -n monitoring
```

**Remove everything.** ShopFlow keeps running. **All stored metrics and logs are deleted and cannot be restored.**

```bash
kubectl delete -k monitoring/shopflow
```

Delete these two objects **before** the uninstall. The operator must still be running to clean them up, or the namespace later stays in `Terminating` for ever:

```bash
kubectl -n monitoring delete prometheus,alertmanager --all
```

```bash
helm uninstall alloy loki monitoring -n monitoring
```

The next command deletes the namespace with its two PVCs. Azure then deletes the two disks, and their cost stops.

```bash
kubectl delete namespace monitoring
```

One small Service stays behind in `kube-system`:

```bash
kubectl -n kube-system delete service monitoring-kube-prometheus-kubelet
```

The object types that the chart added (CRDs, such as `servicemonitors.monitoring.coreos.com`) also stay. They cost nothing and do no harm.

---

## Part 9: Interview answers

**How do you monitor your cluster?**
"I use Prometheus for metrics, Loki for logs and Grafana to show both. node-exporter gives node metrics, kube-state-metrics gives the state of Kubernetes objects, and the app gives its own metrics through Spring Boot Actuator and Micrometer. Alloy runs as a DaemonSet and sends container logs to Loki."

**How does Prometheus find your pods?**
"With a ServiceMonitor. It selects my headless Service by label, so Prometheus sees every pod, not one random pod behind a load balancer. New blue or green pods are found automatically."

**Does HPA need Prometheus?**
"No. CPU and memory HPA uses the Metrics Server, which AKS already has. Prometheus is for history, dashboards and alerts."

**Why Loki and not Elasticsearch?**
"Loki only indexes a few labels, not the full text, so it is cheaper and simpler. The price is that I must choose labels carefully. I use namespace, pod, slot and level, and keep customer IDs inside the log line."

**How do you know that a release is bad?**
"I compare Blue and Green on one dashboard: error rate, p95 and restarts, each with a slot label. If the new slot is worse, I switch the Ingress back."

**What would you improve for production?**
"HTTPS and company login for Grafana, Loki storage in Azure Blob instead of one disk, two Prometheus and three Alertmanager pods, and longer retention. Azure Managed Prometheus and Grafana are also an option when a team does not want to run this itself."

---

## What was tested

Tested on 28 December 2026 on a temporary two-node kind cluster, with Blue and Green installed:

| Test | Result |
|---|---|
| Install times, with image download | Prometheus chart 3 min 17 s, Loki 2 min 28 s, Alloy 2 min 2 s |
| Prometheus targets | All up, including all 4 ShopFlow pods, each read once |
| Dashboards | 29 loaded without errors. Every ShopFlow query was run one by one |
| 10 alert rules, tested with made-up good and bad data | All fire on bad data, none on good data |
| Live slot (Blue) scaled to zero | ShopFlowUnavailable fired after 2 minutes, email sent, "resolved" email after the repair |
| Green in maintenance mode, 800 answers with 503 | ShopFlowHighErrorRate fired after 5 minutes, email sent |
| Alloy restarted | Same number of lines before and after (2384), nothing lost or doubled |
| ShopFlow pods restarted | Lines from before and after the restart are in Loki |
| All log queries in part 5 | Work. The ERROR query found nothing, because there was no error |
| Memory used by the whole stack | About 1.1 GB |
| Rollback and removal | Work. ShopFlow kept running |

Checked on the real AKS cluster without creating anything: AKS accepts the pods, disks and permissions (server-side dry run), and it reports PVC usage.

**Not tested yet:**

- The real installation on AKS. You do this with part 3.
- Opening Grafana with the public IP. AKS accepts the rule in a dry run. The tests above used the private tunnel.
- The "Used" and "Full" columns of the Storage panel. kind does not report disk usage, AKS does.
- Sending through Gmail. The email test used a small fake mail server inside the cluster, without encryption.

