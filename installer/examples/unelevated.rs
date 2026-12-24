// The installer without the bin's requireAdministrator manifest, for end-to-end
// tests against a game copy the user may write to:
//   cargo run --release --example unelevated -- --cli
// (build.rs embeds the manifest only into the wildermouth-installer bin, so this
// one starts without a UAC prompt.) Without --cli it opens the window.

use wildermouth_installer::{cli, gui};

fn main() {
    if std::env::args().any(|a| a == "--cli") {
        cli::run();
    } else {
        gui::run();
    }
}
