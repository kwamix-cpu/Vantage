# Third-party notices

## KWAMSTER

Vantage's hit tiers (their order, labels, default colours and default sounds) follow
KWAMSTER 1.1.0 by builtdoor. The custom crosshair (`vantage.crosshair`: its shapes and pixel geometry,
which `CrosshairShapes` is ported from, its four colour states and defaults, the hit flash, and drawing it
through vanilla's crosshair sprites in `CrosshairMixin`) is adapted from KWAMSTER's crit-aware crosshair.
KWAMSTER is released under the MIT License:

```
MIT License

Copyright (c) builtdoor

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Combat Tracker

Vantage's jump reset detection (`vantage.combat.JumpResets`: timing the real jump against the
damage event on the client's clock, the lookback, cooldown and air/ground windows) and the idea of
carrying shared stats in the link fragment are adapted from Combat Tracker by builtdoor, released
under the same MIT License as above (Copyright (c) 2026 builtdoor).

## Recon

Vantage's measurement of the opponent's reach on hits they land on you (`vantage.combat.OppReach`:
the hitbox and eye history, the ping-sized window, lining up their eye a few ticks after the hit with
your hitbox from about one ping earlier, the motion allowance, and throwing out launched, laggy or
teleporting samples) is adapted from Recon 1.0.0-rc.2 by Liba (`track/ReachTracker.java`), released
under the MIT License:

```
MIT License

Copyright (c) Liba

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Dynamic FPS (ideas only)

The frame-rate states on the Performance tab (a lower cap while minimized, in the background or idle, and tidying
memory when you leave the window, in `vantage.perf.Performance`) follow the idea of Dynamic FPS by Julian Dunskus
(MIT License). No Dynamic FPS code is used.
