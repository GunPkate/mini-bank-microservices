# Kubernetes manifests (kustomize)

```text
k8s/
  base/             the three services: Deployment + Service each, ConfigMap (no Secret)
  dev-infra/        DEV ONLY Postgres, Redis, Kafka, Keycloak (single pods, no persistence)
  overlays/dev/     namespace minibank-dev, base + dev-infra, dev Secret, 2x transfer-service
  overlays/prod/    example: 3 replicas, HPA, PodDisruptionBudgets, NetworkPolicy, Ingress (TLS)
```

## Run on Docker Desktop Kubernetes (or kind / minikube)

```bash
docker compose build                       # builds minibank/<service>:latest, visible to Docker Desktop's cluster
kubectl create namespace minibank-dev
kubectl -n minibank-dev create configmap keycloak-realm --from-file=infra/keycloak/minibank-realm.json
kubectl apply -k k8s/overlays/dev
kubectl -n minibank-dev get pods -w        # wait until all are READY 1/1

# reach the APIs from your machine (one terminal each, or add & on Linux/macOS)
kubectl -n minibank-dev port-forward svc/keycloak 8180:8080
kubectl -n minibank-dev port-forward svc/account-service 8080:8080
kubectl -n minibank-dev port-forward svc/transfer-service 8082:8082
kubectl -n minibank-dev port-forward svc/notification-service 8083:8083
```

The Postman collection then works unchanged. For kind, load images first: `kind load docker-image minibank/transfer-service:latest` (and the others).

Preview what will be applied without touching the cluster: `kubectl kustomize k8s/overlays/dev`.

## What each setting is for

| Setting | Why |
| --- | --- |
| `startupProbe` on `/actuator/health/liveness` | The JVM and Flyway need time; liveness checks start only after the first success |
| `readinessProbe` on `/actuator/health/readiness` | A pod that is starting or shutting down gets no traffic |
| `livenessProbe` | Restarts a stuck JVM only, not on a slow database (that is readiness) |
| `preStop: sleep 5` + `server.shutdown: graceful` | Endpoints are removed first, then in-flight requests finish: zero-downtime rollouts |
| `maxUnavailable: 0`, `maxSurge: 1` | Rolling update never drops capacity |
| Memory limit, no CPU limit | JVM heap sized by `MaxRAMPercentage=75`; CPU limits cause throttling and latency spikes |
| `runAsNonRoot`, UID 10001, read-only root FS, drop all capabilities | Container hardening; only `/tmp` is writable |
| Secret not in `base` | Credentials never live in git; dev overlay generates dev values, prod gets them from a vault |
| Prod `NetworkPolicy` | Only transfer-service (and the ingress for `/v1/accounts`) can reach account-service |
| Prod `Ingress` routes `/v1/transfers` to transfer-service | account-service's money-moving endpoint is never public |
| HPA on transfer-service | Scales with load; safe because idempotency (Redis) and the outbox relay (`SKIP LOCKED`) are multi-instance safe |
