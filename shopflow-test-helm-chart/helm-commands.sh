





---
helm upgrade "shopflow-$COLOUR" oci://ghcr.io/jrthaker24/charts/shopflow-test-helm-chart --version 0.4.0 -n shopflow --reuse-values --set app.maintenanceEnabled=true --wait 
---
helm upgrade shopflow-blue oci://ghcr.io/jrthaker24/charts/shopflow-test-helm-chart --reuse-values --set autoscaling.enabled=false --set replicaCount=3
 