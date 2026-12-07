# Security Policy

## Supported Versions

BastionTerm (`io.github.frank94chan.bastionterm`) targets **Android 16+ (API Level 36+)** exclusively. Security fixes are released on the latest `main` branch and tagged releases.

| Version | Supported |
| :--- | :--- |
| Latest release / `main` | :white_check_mark: |
| Older snapshots | :x: |

## Security Scope

We take security reports seriously across all core security boundaries, including:

- SSH2 (`mwiede/jsch`), TOFU `known_hosts` verification, MITM protections, and JumpHost chaining
- Pure-Kotlin Mosh SSP (`AES-128-OCB3`, bounded zlib decompression, UDP roaming)
- Telnet / Telnet-over-TLS and USB OTG serial permission handling
- SQLCipher 256-bit database encryption, Android Keystore master key isolation, and database recovery flows
- `.btvault` Argon2id + AEAD (`AES-256-GCM` / `ChaCha20-Poly1305`) encrypted vault format
- `BiometricPrompt` app lock, full-screen lock dialog, cross-window `FLAG_SECURE` synchronization, and memory wiping of sensitive credentials
- SFTP path-traversal defenses, SOCKS5 loopback/IPv6 wildcard enforcement, Mosh 64-bit sliding anti-replay window, highlight regex ReDoS step bounds, Bracketed Paste / OSC title control-sequence sanitization, and XML importer XXE protections

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub Issues, discussions, or pull requests.**

Instead, please report them privately via GitHub Security Advisories:

- **Security Advisory**: <https://github.com/Frank94Chan/BastionTerm/security/advisories/new>

When reporting, please include:

1. Affected component or file path
2. Clear reproduction steps or proof-of-concept
3. Device / Android 16+ version and app version / Git commit hash (from「关于软件与版本」, redacting any private hostnames or credentials)
4. Potential impact and any suggested remediation

We aim to acknowledge receipt within **72 hours** and coordinate disclosure responsibly after a fix is verified and released.
