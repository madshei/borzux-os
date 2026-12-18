# Borzux OS — Main Roadmap
Developed by Madshei. Core First. Security by Design. Graphics Later.

## Phase I — Core & HyperEngine
- H0 Headless Foundation
- H1 Universal Engine API
- H2 Multi-Distro Factory
- H2.1 Modular Core & UI Polish
- H2.2 Multi-Distro Stabilization (Build 105 functional baseline; performance and real migration exceptions remain open)
- H3 Native & QEMU Engine (Stages 1–6 passed within development integration scope; Stage 7 multi-distro and persistence next; WASM remains the only qualified full-distribution engine)
- H4 KVM / AVF / pKVM (conditional on device support)
- H5 Intelligent Multi-Hybrid
- H6 Multi-Hybrid Stable
- H6.1 Borzux Identity, Wiki & Documentation (offline, before H7)
- H7 Infrastructure Security Audit & Trusted Release (mandatory gate before graphics)

## Phase II — Graphics & Desktop
- G1 Graphics & Device Bridge
- G2 X11 / Wayland
- G3 OpenGL / Vulkan
- G4 Audio & Multimedia
- G5 Xfce Integration
- G6 Borzux Exclusive Theme
- G7 Graphical App Center
- G8 Android TV & Adaptive Desktop
- G9 Graphics Optimization
- G10 Graphical Stable
- G11 Full Application Security Audit & Trusted Release (Core, Engine, Graphics and their interfaces; mandatory before final public stable release)

Security by design throughout; H7 and G11 are comprehensive gates, not reasons to postpone fixes.
H2.2 requires full distribution qualification, not boot alone. Build 105 CI: seven distributions, 28 scenarios; final Android tests 5/6. Fedora DNF cache-only timed out at 120.606 s; real legacy data migration is unverified. These are not closed by entering H3. No destructive data migration without consent.
WASM remains a compatibility engine; alternative engines are subject to device capability and isolation.

In loving memory of my brother.
