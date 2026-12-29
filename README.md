# Betts.TV for Roku

- `starter/` is put on a Roku once. It never has to change: each time it opens, it reads `live/roku.json` and loads the app named there.
- `app/` is the app itself, a Roku component library called `BettsTV`. Its own parts are created as `BettsTV:Name`.
- `live/` is what Rokus download. `./build.sh` fills it. Raise the version in `app/manifest` and `app/components/Shared.brs` first, since a Roku may keep an address it already knows.

To undo a version, point `live/roku.json` at an older zip. TVs that joined the beta read `live/roku-beta.json`.

`tools/art.py` draws the pictures and films of each holiday look from the theme repository into `live/looks/`.

Tests: each push that touches `test/` runs the app in a simulator against a throwaway Jellyfin of the version our server has (`test/server.py`). It uses the starter and the app named in `live/roku-beta.json`, exactly as published (`test/teach.py` first teaches the simulator two things a Roku does by itself). Playing on a real Roku, its speed and its memory are not tested by this.
