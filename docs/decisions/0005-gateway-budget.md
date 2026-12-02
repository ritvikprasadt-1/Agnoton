# 0005 Reserve the worst-case cost before asking a provider

Gateway v0 reuses the verified first-token timeout and failover logic from S7. A UTC-dated SQLite Durable Object atomically reserves the configured worst-case cost for two attempts alongside device, IP and global quotas. A stopped or failed request keeps its reservation for the day. The Worker verifies a seven-day signed device session and accepts new sessions under an IP limit. The app stores its issued session and never receives provider credentials. Attestation and provider usage reconciliation are pending platform integration.
