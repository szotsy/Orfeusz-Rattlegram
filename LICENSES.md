# License overview

This repository contains code under more than one license. The root `LICENSE` file is the complete GNU GPL version 3 text, but it does **not** replace the licenses of upstream or third-party components.

| Component | License | Details |
|---|---|---|
| Original Orfeusz-specific application code and contributions | GPL-3.0-only | See [LICENSE](LICENSE) |
| Imported Rattlegram source | 0BSD | See [RATTLEGRAM-0BSD.txt](THIRD_PARTY_LICENSES/RATTLEGRAM-0BSD.txt) |
| MapLibre Native Android SDK | BSD-2-Clause | See [MAPLIBRE-BSD-2-CLAUSE.txt](THIRD_PARTY_LICENSES/MAPLIBRE-BSD-2-CLAUSE.txt) |
| AndroidX and Material Components dependencies | Apache-2.0 | See upstream project notices |
| Map data and styles | Separate data/style terms | See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) |

## Important

- Preserve upstream copyright headers and license files.
- Do not apply the root GPL notice retroactively to code that remains under the upstream 0BSD license.
- Keep all third-party notices in source distributions and in any redistributed binary package as required by the relevant licenses.
- The exact transitive dependency inventory can change when dependency versions change. Recheck it for each release.
