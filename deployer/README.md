# Lingua Optima — Web Deployer Dashboard & Logs Console

Ultra-lightweight web deployment dashboard and Docker log viewer for the `tvbox` server.

## Capabilities
1. **1-Click Redeploy**: Triggers remote rebuild pipeline (`git fetch`, `git reset --hard origin/main`, `docker compose build`, `docker compose up -d`).
2. **Real-Time SSE Terminal**: Line-by-line live build log streaming with ANSI color rendering, auto-scroll, and duration tracking.
3. **Concurrent Build Protection**: Mutex locking prevents overlapping deployments from running simultaneously.
4. **Docker Logs Viewer**: Inspects container logs for any service (`backend`, `frontend`, `db`, `redis`, `adminer`) across 100/300/1000 trailing lines with individual container restart controls.
5. **System Status**: Displays active commit hash, branch, pending upstream commits relative to `origin/main`, RAM and disk usage, and container uptime.
6. **Security**:
   - Access key authentication (`DEPLOY_SECRET`, default `lingua2026`).
   - Built-in support for Cloudflare Access (`Cf-Access-Authenticated-User-Email` header).

---

## Architecture
- Built solely on Python 3 standard library (`http.server.ThreadingHTTPServer`, `subprocess`, `threading`, `queue`).
- **Zero external dependencies** (does not require `pip install`).
- Minimal memory footprint (~11 MB RAM) suited for TV-Box hosts.
- Managed as a user systemd background service (`lingua-deployer.service`), auto-starting on boot (`loginctl enable-linger home`).

---

## Connecting `deploy.mybsu.online` in Cloudflare

The Cloudflare Tunnel (`angry_banach`) runs on the host with `--network host`.

To expose the dashboard domain:
1. Open **Cloudflare Zero Trust** (`one.dash.cloudflare.com`).
2. Navigate to **Networks** -> **Tunnels**.
3. Select the tunnel (`19fd7865-6872-4363-bd4c-a86e87181326`).
4. Click **Configure** -> **Public Hostname** -> **Add a public hostname**:
   - **Subdomain**: `deploy`
   - **Domain**: `mybsu.online`
   - **Type**: `HTTP`
   - **URL**: `localhost:7777`
5. Click **Save hostname**.

After saving, `https://deploy.mybsu.online` will route directly to the deployer dashboard.

---

## Managing the Host Service

```bash
# Service status
systemctl --user status lingua-deployer.service

# Restart service
systemctl --user restart lingua-deployer.service

# Stream service logs
journalctl --user -u lingua-deployer.service -f
```

## Changing the Access Secret
Set the secret inside `/home/home/lingua-optima/.env` on the host:
```env
DEPLOY_SECRET=your_secret_password
```
Then restart the service: `systemctl --user restart lingua-deployer.service`.
