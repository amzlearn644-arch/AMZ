# Third-party notices

This application bundles **tev (Thermal Expansion Valve)** by str4d:
https://github.com/str4d/tev

tev is dual-licensed under either the Apache License, Version 2.0, or the MIT License.
License texts:
- https://github.com/str4d/tev/blob/main/LICENSE-APACHE
- https://github.com/str4d/tev/blob/main/LICENSE-MIT

The Windows verifier executable also uses **Dokan** runtime components built from the Dokan Rust wrapper's bundled Dokan source:
https://github.com/dokan-dev/dokan-rust

The Dokan Rust wrapper is MIT-licensed. Its build script creates the matching `dokan2.dll` runtime, which is bundled alongside the verifier. See:
https://github.com/dokan-dev/dokan-rust/blob/master/LICENSE

The bundled executables are built by GitHub Actions. Neither tev nor Dokan is affiliated with Valve or Dota 2.
