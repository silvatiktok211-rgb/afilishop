# Architecture rules

- Track live attendance in a per-user membership table before changing aggregate viewer counts, because caller-supplied joins must be idempotent.
- Android screen data uses stale-while-revalidate with shared refresh windows, so navigation never clears usable content or repeats fresh requests.
- The web age gate blocks navigation only on an enabled, account-scoped snapshot; refresh failures preserve the last decision without granting server-side permissions.- Video posts run a pre-publish adult-content check (description + one frame) via checkVideoBeforePublish; it fails open on AI errors so posting never breaks.
