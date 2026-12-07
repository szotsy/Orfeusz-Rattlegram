# Third-party notices

Orfeusz Rattlegram includes or uses third-party software and map data. Their original copyright and license terms remain in effect. These terms are separate from the GNU GPL-3.0-only license used for original Orfeusz-specific contributions.

## Rattlegram — 0BSD

- Author: Ahmet Inan
- Upstream: https://github.com/aicodix/rattlegram
- Imported version: 1.19
- Imported commit: `c850991f74970b382790d87565388adadb3ea95a`
- License text: [THIRD_PARTY_LICENSES/RATTLEGRAM-0BSD.txt](THIRD_PARTY_LICENSES/RATTLEGRAM-0BSD.txt)

The original copyright and 0BSD license notice must be retained with the relevant source files and distributions.

## MapLibre Native Android — BSD 2-Clause

- Component: `org.maplibre.gl:android-sdk:13.6.1`
- Upstream: https://github.com/maplibre/maplibre-native
- License text: [THIRD_PARTY_LICENSES/MAPLIBRE-BSD-2-CLAUSE.txt](THIRD_PARTY_LICENSES/MAPLIBRE-BSD-2-CLAUSE.txt)

MapLibre's Android SDK also uses additional third-party libraries. Their notices and licenses are documented by the upstream MapLibre project.

## AndroidX and Material Components — Apache License 2.0

Direct Android dependencies include AndroidX AppCompat and ConstraintLayout, and Google's Material Components for Android. These projects are distributed under the Apache License 2.0.

- Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0
- AndroidX: https://developer.android.com/jetpack/androidx
- Material Components: https://github.com/material-components/material-components-android

MapLibre's transitive dependencies also include components under Apache License 2.0 and other permissive licenses. Refer to the relevant upstream license notices for the complete dependency inventory.

## Map data and style attribution

The map view displays attribution for OpenStreetMap contributors and OpenFreeMap. Map data and map styles are separate from the application source code and remain subject to their own terms.

- OpenStreetMap copyright and ODbL attribution: https://www.openstreetmap.org/copyright
- OpenFreeMap: https://openfreemap.org/

Before redistributing an APK, retain all applicable third-party notices and verify the licenses of the exact dependency versions included in that build.
