# Architecture rules

- Track live attendance in a per-user membership table before changing aggregate viewer counts, because caller-supplied joins must be idempotent.
- Android screen data uses stale-while-revalidate with shared refresh windows, so navigation never clears usable content or repeats fresh requests.