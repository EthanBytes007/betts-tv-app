# Betts.TV for Roku

- `starter/` is put on a Roku once. It never has to change: each time it opens, it reads `live/roku.json` and loads the app named there.
- `app/` is the app itself, a Roku component library called `BettsTV`. Its own parts are created as `BettsTV:Name`.
- `live/` is what Rokus download. `./build.sh` fills it. Raise the version in `app/manifest` and `app/source/shared.brs` first, since a Roku may keep an address it already knows.

To undo a version, point `live/roku.json` at an older zip. TVs that joined the beta read `live/roku-beta.json`.
