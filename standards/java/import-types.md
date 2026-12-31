---
name: java-import-types
description: Use when referring to a type from Minecraft, Fabric or another library in Java code.
---

# Import types instead of spelling out their packages

Refer to a type by its simple name and import it at the top of the file. A package name in the middle of a statement makes the line long and hides the dependency from anyone who scans the imports.

The one exception is a mixin `target` string, which must hold the full descriptor.

## Bad

```java
var screen = eu.pb4.sgui.api.SguiUtils.getCurrentGui(player);
```

## Good

```java
import eu.pb4.sgui.api.SguiUtils;

var screen = SguiUtils.getCurrentGui(player);
```

## Check

Review. `python -B quality.py --format` sorts and groups the imports.
