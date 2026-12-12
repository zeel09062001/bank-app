// NovaBank frontend: serves the web UI and forwards /api calls to the Spring Boot backend.
const express = require("express");
const { createProxyMiddleware } = require("http-proxy-middleware");

const PORT = Number(process.env.PORT || 3000);
const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080";

const app = express();

// Health check for Kubernetes probes and the load balancer
app.get("/healthz", (_req, res) => res.send("ok"));

// Forward every /api/... request to the backend
app.use(
  createProxyMiddleware({
    target: BACKEND_URL,
    changeOrigin: true,
    pathFilter: "/api",
    proxyTimeout: 30000,
    on: {
      error: (_err, _req, res) => {
        res.writeHead?.(502, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: "Backend unavailable" }));
      },
    },
  })
);

// The website (index.html, styles.css, app.js)
app.use(express.static("public", { maxAge: 0 }));

const server = app.listen(PORT, () => {
  console.log(`Frontend on :${PORT}, forwarding /api to ${BACKEND_URL}`);
});

// Finish open requests before Kubernetes stops the pod
process.on("SIGTERM", () => server.close(() => process.exit(0)));
