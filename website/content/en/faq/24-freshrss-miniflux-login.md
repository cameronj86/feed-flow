---
title: "Which password do I use for FreshRSS or Miniflux?"
weight: 240
---

FeedFlow connects through the Google Reader API, which uses its own password:

- **FreshRSS**: set an API password in FreshRSS under **Settings → Profile**, and use your instance's API address as the server URL.
- **Miniflux**: enable the Google Reader API under **Settings → Integrations → Google Reader** and use the username and password set there. API tokens aren't used.

If login succeeds but sync fails with “the server rejected the sync token”, your server is probably behind a reverse proxy that doesn't forward the `Authorization` header. Configure the proxy to pass it through.

On desktop, FeedFlow can connect to a FreshRSS or Miniflux server with a self-signed certificate. When you sign in, it shows the certificate's fingerprint and asks whether to trust it. The trust covers only that certificate on that server, and disconnecting the account removes it. If the server gets a new certificate, disconnect and connect again.

Self-signed certificates aren't supported on Android and iOS, or for feeds you add by URL. On Android and iOS, FeedFlow says it couldn't verify the server's certificate.
