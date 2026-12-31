---
name: git-review-pack-sources
description: Use when adding or changing shaders, models, textures or other pack assets.
---

# Review pack sources

Include only assets the project has permission to distribute. Check both the
source tree and the published archives. The client can supply game libraries
through its shader interface at runtime.

## Bad

Copy a game's shader library into the pack and assume that a credit in
`NOTICE` grants permission to redistribute it.

## Good

Keep the picker layout in the project's vertex shader. Refer to the projection
library by its client resource name.

```glsl
#include <minecraft:projection.glsl>
```

## Check

1. Review each asset's origin and any required attribution in [NOTICE](../../NOTICE).
2. Inspect the history that readers can access, including older paths for replaced assets.
3. Run the [package checks](../../docs/testing.md#full-build). The standard JAR must contain the reviewed shader and the plain JAR must omit it.
4. Test the picker and ordinary text in the [client checklist](../../docs/testing.md#real-client-checklist).
