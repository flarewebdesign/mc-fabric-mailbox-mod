---
name: python-pin-and-verify-downloads
description: Use when a script downloads a tool or dependency, or when changing a dependency version.
---

# Pin every download and verify its hash

A script downloads only an exact version from a fixed URL, and checks the file's SHA-256 against a value stored in the script before using it. This holds for a cached copy too, so a damaged or replaced file is caught on every run.

To update a dependency, change the URL and the hash together in one commit.

## Bad

```python
urllib.request.urlretrieve("https://example.com/formatter-latest.jar", path)
subprocess.run(["java", "-jar", path], check=True)
```

The build runs whatever that address serves today.

## Good

```python
def tool(artifact: str, checksum: str) -> Path:
    path = CACHE / Path(artifact).name
    if path.exists():
        data = path.read_bytes()
    else:
        with urllib.request.urlopen(MAVEN_CENTRAL + artifact, timeout=45) as response:
            data = response.read()
    if hashlib.sha256(data).hexdigest() != checksum:
        raise SystemExit(f"Unexpected SHA-256 for {path.name}")
    if not path.exists():
        path.write_bytes(data)
    return path
```

## Check

[`quality.py`](../../quality.py) stops if the cached or downloaded file fails verification. [`build_support.py`](../../build_support.py) can replace a corrupt cache entry only after verifying a fresh download. Neither uses unverified bytes. Review the pins and their sources with each dependency change. The Gradle wrapper pins its own distribution hash in [`gradle-wrapper.properties`](../../gradle/wrapper/gradle-wrapper.properties).
