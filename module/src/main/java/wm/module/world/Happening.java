package wm.module.world;

/** Something that befell someone: the event it is, whose, and its line. Two that say the same are one. */
final class Happening {
    final String event;
    final String side;
    final String text;

    Happening(String event, String side, String text) {
        this.event = event;
        this.side = side;
        this.text = text;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Happening && ((Happening) o).text.equals(text);
    }

    @Override
    public int hashCode() {
        return text.hashCode();
    }
}
