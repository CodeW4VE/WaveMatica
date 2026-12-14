# libs

`mankelist-<version>.jar`: the 1.21 build of [MankeList](https://github.com/CodeW4VE/MankeList), the shared
material list that WaveMatica 1.0+ bundles (jar-in-jar, see `build.gradle`). To update it, build MankeList
(`python3 tools/multiversion.py 1.21` in its repo), copy `build/multiversion/mankelist-<version>+1.21.jar` here and
change `mankelist_version` in `gradle.properties`.
