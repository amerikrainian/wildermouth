# Attribution

This installer is adapted from the Non-Visual Calculus installer by Rashad Naqeeb
(https://github.com/rashadnaqeeb/NonVisualCalculus), used under the MIT License.

It comes by way of the installers of Guildrun Access and Slice and Dice Access
(https://github.com/amerikrainian/guildrun-access,
https://github.com/amerikrainian/snd-access).

The adaptation replaces the BepInEx-based install flow with this game's:
Wildermyth detection (Steam), the `mods/wildermouth` file layout, and
`config.json` launcher patching. The managed install/uninstall design —
install manifest, backups of overwritten files, orphan pruning on upgrade,
release discovery and changelog display from GitHub releases — is carried over.

## Original license

MIT License

Copyright (c) 2026 Rashad Naqeeb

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
