# Viransky Launcher 0.3.0

Universal Windows launcher and mod manager, black/green interface. CSC sources are untouched, and the runtime UI no longer references CSC.

## What works in this release
- Multiple local guest nicknames, selection, removal, persisted metadata. Guests do not replace Minecraft credentials/license.
- Microsoft OAuth device-code flow using the developer's own registered public-client ID. The Rust backend polls Microsoft, then requests Xbox Live/XSTS and Minecraft Services, checks ownership and retrieves the Java profile. Verified Microsoft profile names are selectable for this session. Access tokens stay in native memory during verification and are discarded; no passwords, secrets, tokens or refresh tokens are written to disk or returned to the UI. This flow has not been tested against a real approved app/account.
- Separate instance directories, profile name, version, loader, memory; fetches release list from Mojang's version manifest. Copy path/JVM options or open the folder.
- Modrinth search filtered by game version and loader. Install one compatible version's primary JAR, verifying SHA-512 and size from its HTTPS metadata. Existing files are not silently overwritten. Required dependencies are reported but not recursively installed; duplicate versions with different filenames need manual management.
- CurseForge mod catalog uses the official API with a user-provided API key (only in memory); open the project's site for downloads. No key is bundled, and file redistribution restrictions are not bypassed.
- Server address list, copy to clipboard, remove. The user connects from Minecraft's multiplayer menu.
- Launch button opens the installed official Minecraft Launcher, including standard Windows paths / Start menu lookup. Does not yet install Minecraft, Java or loader binaries, directly launch a profile, pass saved server addresses, or transfer the selected account/tokens to the official launcher. Create/select a matching Fabric/Forge/etc installation in the official launcher and set the Viransky instance path and JVM memory.

## Credentials required for live integrations
Register your own public desktop application in Microsoft Entra with personal Microsoft accounts and public-client device code authorization. Microsoft/Xbox/Minecraft Services access may require separate approval. Use only your own approved application ID, not IDs copied from another launcher. If Minecraft Services returns 403, approval is required; there is no bypass. Minecraft Java entitlement verification requires a real licensed account. Microsoft profile selection is local in the Viransky interface; the official launcher still handles actual game sign-in.
- Microsoft device flow: https://learn.microsoft.com/en-us/entra/identity-platform/v2-oauth2-device-code
- Modrinth API: https://docs.modrinth.com/api/
- CurseForge API: https://docs.curseforge.com/rest-api/
- Minecraft EULA: https://www.minecraft.net/en-us/eula

## Build
Players need no Node.js. GitHub Actions **Viransky Launcher** runs JS/Node tests (including a mocked native bridge), Rust tests and packages Windows EXE/NSIS. The installer is not code-signed. To build locally on Windows: Node.js 24+, Rust stable, MSVC Build Tools and WebView2.
```sh
npm test
node scripts/make-icon.mjs
cargo install tauri-cli --version "^2" --locked
cargo test --manifest-path src-tauri/Cargo.toml
cargo tauri build --bundles nsis
```
Legacy CSC update tools and local account server from 0.2 remain in the source tree, but are unused by 0.3. No third-party binaries or game files are distributed.
