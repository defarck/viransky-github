# CSC static distribution
Production publishing location: `main/launcher/distribution/`, or another trusted HTTPS directory configured in the launcher.
Place only authorized mod JARs in `assets/` (use stable filenames such as `arena-core.jar` across updates), then run from launcher/:
```sh
node scripts/make-manifest.mjs 0.23.0
```
Publish `manifest.json` and `assets/` together. Include Arena Core, compatible Fabric API, Venomloom and Battle Mechanics only if you have permission to redistribute each. The installer does not bundle Minecraft, Fabric Loader or third-party launchers. No placeholder manifest is published: an absent manifest correctly reports that the release is unavailable. Extra JARs are not deleted automatically; use an isolated profile and avoid versioned duplicate filenames.
