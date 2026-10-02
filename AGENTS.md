# Architecture rules

- Track live attendance in a per-user membership table before changing aggregate viewer counts, because caller-supplied joins must be idempotent.