---
name: java-keep-state-private
description: Use when adding a field to a Java class or changing a value that another class holds.
---

# Keep mutable state private

A field that can change is `private`. Other classes read and change it through methods that name the action. The class can then keep its own rules, and a search for the method finds every place that changes the value.

Constants, record components and `final` fields may be visible to the package.

## Bad

```java
public final class Letter {
    NameAndId to;
    String subject = "";
}

draft.to = null;
```

Any class in the package can put the draft into any state.

## Good

```java
public final class Letter {
    private NameAndId to;
    private String subject = "";

    void addressTo(NameAndId recipient) {
        to = recipient;
    }

    void clearRecipient() {
        to = null;
    }
}

draft.clearRecipient();
```

## Check

Review.
