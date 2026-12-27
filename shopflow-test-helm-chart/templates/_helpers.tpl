{{/*
=====================================================================
_helpers.tpl: named templates (reusable snippets) for this chart.
A file whose name starts with "_" is not rendered as a Kubernetes manifest.
Helm only reads its "define" blocks, so other files can "include" them.
Names are global, so each one starts with the chart name: <chart>.<purpose>
=====================================================================
*/}}

{{/*
Short app name. values.yaml sets nameOverride: "shopflow".
*/}}
{{- define "shopflow-test-helm-chart.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
Full name used for most resources.
Kubernetes names are limited to 63 characters (DNS rule), hence trunc 63.
If the release name already contains the app name, the release name is used alone:
  release "shopflow"      -> "shopflow"
  release "shopflow-blue" -> "shopflow-blue"
  release "demo"          -> "demo-shopflow"
*/}}
{{- define "shopflow-test-helm-chart.fullname" -}}
{{- if .Values.fullnameOverride }}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- $name := default .Chart.Name .Values.nameOverride }}
{{- if contains $name .Release.Name }}
{{- .Release.Name | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- printf "%s-%s" .Release.Name $name | trunc 63 | trimSuffix "-" }}
{{- end }}
{{- end }}
{{- end }}

{{/*
Chart name and version, for the helm.sh/chart label. "+" is not allowed in label values.
*/}}
{{- define "shopflow-test-helm-chart.chart" -}}
{{- printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
Version of the running application: image.tag if set, otherwise appVersion from Chart.yaml.
*/}}
{{- define "shopflow-test-helm-chart.appVersion" -}}
{{- default .Chart.AppVersion .Values.image.tag | trunc 63 }}
{{- end }}

{{/*
Full image reference: <repository>:<tag>
required: stops the install with a message if image.repository is empty.
The check after it catches a tag written inside the repository ("shopflow:1.0.0"),
which would render as "shopflow:1.0.0:1.0.0".
*/}}
{{- define "shopflow-test-helm-chart.image" -}}
{{- $repository := required "image.repository is required, for example ghcr.io/jrthaker24/shopflow" .Values.image.repository -}}
{{- $lastPart := $repository | splitList "/" | last -}}
{{- if contains ":" $lastPart -}}
{{- fail (printf "image.repository %q contains a tag. Put only the repository there and the tag in image.tag." $repository) -}}
{{- end -}}
{{- printf "%s:%s" $repository (include "shopflow-test-helm-chart.appVersion" .) }}
{{- end }}

{{/*
Common labels: on every resource.
*/}}
{{- define "shopflow-test-helm-chart.labels" -}}
helm.sh/chart: {{ include "shopflow-test-helm-chart.chart" . }}
{{ include "shopflow-test-helm-chart.selectorLabels" . }}
app.kubernetes.io/version: {{ include "shopflow-test-helm-chart.appVersion" . | quote }}
app.kubernetes.io/part-of: shopflow
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end }}

{{/*
Selector labels: how the Services and the StatefulSet find "their" pods.
Only values that never change: a StatefulSet selector cannot be changed after install.
*/}}
{{- define "shopflow-test-helm-chart.selectorLabels" -}}
app.kubernetes.io/name: {{ include "shopflow-test-helm-chart.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end }}

{{/*
Name of the service account.
*/}}
{{- define "shopflow-test-helm-chart.serviceAccountName" -}}
{{- if .Values.serviceAccount.create }}
{{- default (include "shopflow-test-helm-chart.fullname" .) .Values.serviceAccount.name }}
{{- else }}
{{- default "default" .Values.serviceAccount.name }}
{{- end }}
{{- end }}

{{/*
Name of the headless Service. A named template that calls another named template.
*/}}
{{- define "shopflow-test-helm-chart.headlessServiceName" -}}
{{- printf "%s-headless" (include "shopflow-test-helm-chart.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/*
StorageClass name for the audit volume.
  storageClass.create: true  -> storage.storageClass.name, or a generated unique name
  storageClass.create: false -> storage.storageClassName ("" means the cluster default)
*/}}
{{- define "shopflow-test-helm-chart.storageClassName" -}}
{{- if .Values.storage.storageClass.create -}}
{{- default (printf "%s-%s-audit-sc" .Release.Namespace (include "shopflow-test-helm-chart.fullname" .)) .Values.storage.storageClass.name | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- .Values.storage.storageClassName -}}
{{- end -}}
{{- end }}

{{/*
Turns one entry of .Values.probes (startup, liveness or readiness) into a Kubernetes probe.
Called with that entry as ".", for example:
  include "shopflow-test-helm-chart.probe" .Values.probes.liveness
withPayload and writeToLog are not Kubernetes fields, so they are left out on purpose.
*/}}
{{- define "shopflow-test-helm-chart.probe" -}}
{{- $type := default "httpGet" .probeType -}}
{{- $path := "/" -}}
{{- with .special -}}
{{- if .enabled -}}
{{- $path = .path -}}
{{- end -}}
{{- end -}}
{{- if eq $type "tcpSocket" -}}
tcpSocket:
  port: {{ .port }}
{{- else -}}
httpGet:
  path: {{ $path }}
  port: {{ .port }}
{{- end }}
initialDelaySeconds: {{ .initialDelaySeconds | default 0 }}
periodSeconds: {{ .periodSeconds }}
timeoutSeconds: {{ .timeoutSeconds }}
successThreshold: {{ .successThreshold }}
failureThreshold: {{ .failureThreshold }}
{{- end }}

{{/*
Checks the values before anything is created. "fail" stops helm install/upgrade/template
with the message. Called once from statefulset.yaml; it prints nothing when all is well.
*/}}
{{- define "shopflow-test-helm-chart.validateValues" -}}
{{- if and .Values.autoscaling.enabled (not (dig "requests" "cpu" "" (.Values.resources | default dict))) -}}
{{- fail "autoscaling.enabled=true needs resources.requests.cpu: the HPA measures CPU as a percentage of the request." -}}
{{- end -}}
{{- end }}
