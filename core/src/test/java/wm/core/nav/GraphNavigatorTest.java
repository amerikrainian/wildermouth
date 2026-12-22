package wm.core.nav;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import wm.contracts.speech.SpeechPipeline;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphNavigatorTest {
    // The navigator's own wording comes from Loc; install the English lines
    // the assertions read.
    @org.junit.jupiter.api.BeforeEach
    void installWording() {
        java.util.Map<String, String> ui = new java.util.HashMap<String, String>();
        ui.put("nav.search_cleared", "search cleared");
        java.util.Map<String, java.util.Map<String, String>> tables =
                new java.util.HashMap<String, java.util.Map<String, String>>();
        tables.put("ui", ui);
        wm.core.loc.Loc.installFallback(tables);
        wm.core.loc.Loc.install(wm.core.loc.Loc.FALLBACK_LANGUAGE,
                java.util.Collections.<String, java.util.Map<String, String>>emptyMap());
    }

    static final class Capture {
        final SpeechPipeline pipeline = new SpeechPipeline();
        final List<String> lines = new ArrayList<String>();

        Capture() {
            pipeline.setTap(new SpeechPipeline.Tap() {
                @Override
                public void spoken(String cleanText, boolean interrupt, String source) {
                    lines.add((interrupt ? "!" : "") + cleanText);
                }
            });
        }
    }

    static class ListScreen extends AccessScreen {
        final List<String> items;
        boolean active = true;

        ListScreen(String... items) {
            this.items = new ArrayList<String>(Arrays.asList(items));
        }

        @Override
        public String key() {
            return "list";
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public String screenName() {
            return "Test list";
        }

        @Override
        public void build(GraphBuilder b) {
            for (String i : items) {
                NodeVtable vt = new NodeVtable();
                vt.announcements = Arrays.asList(NodeAnnouncement.of(i));
                b.addItem(ControlId.structural(i), vt);
            }
        }
    }

    @Test
    void landingAnnouncesOnceThenStaysQuiet() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        nav.attach(new ListScreen("alpha", "beta"));
        nav.ensureFocus();
        nav.ensureFocus();
        nav.ensureFocus();
        assertEquals(Arrays.asList("alpha"), cap.lines); // queued landing, exactly once
    }

    // Two headings of tabs, then a button in the same stop.
    static final class TabScreen extends ListScreen {
        String open = "b";

        @Override
        public void build(GraphBuilder b) {
            b.pushContext("one");
            tab(b, "a");
            tab(b, "b");
            b.popContext();
            b.pushContext("two");
            tab(b, "c");
            b.popContext();
            NodeVtable vt = new NodeVtable();
            vt.announcements = Arrays.asList(NodeAnnouncement.of("button"));
            b.addItem(ControlId.structural("button"), vt);
        }

        private void tab(GraphBuilder b, final String name) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = wm.core.graph.ControlTypes.TAB;
            vt.announcements = Arrays.asList(NodeAnnouncement.of(name));
            vt.selected = new java.util.function.BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                    return name.equals(open);
                }
            };
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    open = name;
                }
            };
            b.addItem(ControlId.structural(name), vt);
        }
    }

    @Test
    void tabsRunLeftToRightAcrossHeadingsAndOpenAsFocusLands() {
        TabScreen s = new TabScreen();
        GraphNavigator nav = new GraphNavigator(new Capture().pipeline);
        nav.attach(s);
        nav.ensureFocus();
        assertEquals(ControlId.structural("b"), nav.focusedId()); // the open one
        nav.onAction(NavAction.RIGHT);
        assertEquals("c", s.open);
        nav.onAction(NavAction.LEFT);
        assertEquals("b", s.open);
        assertTrue(nav.wouldHandle(NavAction.HOME));
        nav.onAction(NavAction.HOME);
        assertEquals("a", s.open);
        nav.onAction(NavAction.END);
        assertEquals("c", s.open);
    }

    @Test
    void goingBackUpToTabsLandsOnTheOpenOne() {
        TabScreen s = new TabScreen();
        GraphNavigator nav = new GraphNavigator(new Capture().pipeline);
        nav.attach(s);
        nav.ensureFocus();
        nav.onAction(NavAction.DOWN);
        assertEquals(ControlId.structural("button"), nav.focusedId());
        nav.onAction(NavAction.UP);
        assertEquals(ControlId.structural("b"), nav.focusedId());
        assertEquals("b", s.open);
    }

    @Test
    void anArrowTheControlTakesFollowsNoEdge() {
        Capture cap = new Capture();
        final List<wm.core.graph.GraphDir> taken = new ArrayList<wm.core.graph.GraphDir>();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        nav.attach(new ListScreen("alpha", "beta") {
            @Override
            public void build(GraphBuilder b) {
                NodeVtable vt = new NodeVtable();
                vt.announcements = Arrays.asList(NodeAnnouncement.of("map"));
                vt.onArrow = new NodeVtable.Arrow() {
                    @Override
                    public void arrow(wm.core.graph.GraphDir dir) {
                        taken.add(dir);
                    }
                };
                b.addItem(ControlId.structural("map"), vt);
                super.build(b);
            }
        });
        nav.ensureFocus();
        assertTrue(nav.onAction(NavAction.DOWN));
        assertTrue(nav.onAction(NavAction.LEFT));
        assertEquals(Arrays.asList(wm.core.graph.GraphDir.DOWN, wm.core.graph.GraphDir.LEFT), taken);
        assertEquals(Arrays.asList("map"), cap.lines);
    }

    @Test
    void anArrowAtTheEdgeStaysWithAScreenThatKeepsThem() {
        GraphNavigator nav = new GraphNavigator(new Capture().pipeline);
        ListScreen plain = new ListScreen("alpha", "beta");
        nav.attach(plain);
        nav.ensureFocus();
        assertTrue(!nav.onAction(NavAction.UP)); // nothing above: the game's
        nav.attach(new ListScreen("alpha", "beta") {
            @Override
            public boolean keepsArrows() {
                return true;
            }
        });
        nav.ensureFocus();
        assertTrue(nav.onAction(NavAction.UP));
        assertTrue(nav.onAction(NavAction.LEFT));
        assertEquals(ControlId.structural("alpha"), nav.focusedId());
    }

    @Test
    void homeAndEndGoToAControlThatKnowsItsEdges() {
        final List<Boolean> asked = new ArrayList<Boolean>();
        GraphNavigator nav = new GraphNavigator(new Capture().pipeline);
        nav.attach(new ListScreen("alpha", "beta") {
            @Override
            public void build(GraphBuilder b) {
                NodeVtable vt = new NodeVtable();
                vt.announcements = Arrays.asList(NodeAnnouncement.of("tile"));
                vt.onEdge = new NodeVtable.Edge() {
                    @Override
                    public void edge(boolean first) {
                        asked.add(first);
                    }
                };
                b.addItem(ControlId.structural("tile"), vt);
                super.build(b);
            }
        });
        nav.ensureFocus();
        assertTrue(nav.wouldHandle(NavAction.END));
        assertTrue(nav.onAction(NavAction.HOME));
        assertTrue(nav.onAction(NavAction.END));
        assertEquals(Arrays.asList(true, false), asked);
        nav.onAction(NavAction.DOWN);
        nav.onAction(NavAction.END); // a plain list: its last item
        assertEquals(ControlId.structural("beta"), nav.focusedId());
    }

    @Test
    void whatWasCrossedIsSpokenAheadOfTheLandingOnce() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        nav.attach(new ListScreen("alpha", "beta"));
        nav.ensureFocus();
        nav.focusNode(ControlId.structural("beta"), true, true, "River");
        nav.ensureFocus();
        nav.focusNode(ControlId.structural("alpha"), true, true);
        nav.ensureFocus();
        assertEquals(Arrays.asList("alpha", "!River, beta", "!alpha"), cap.lines);
    }

    @Test
    void aFocusRequestedWhileFirstBuildingIsTheLanding() {
        Capture cap = new Capture();
        final GraphNavigator nav = new GraphNavigator(cap.pipeline);
        nav.attach(new ListScreen("alpha", "beta") {
            private boolean asked;

            @Override
            public void build(GraphBuilder b) {
                super.build(b);
                if (!asked) {
                    asked = true;
                    nav.focusNode(ControlId.structural("beta"), false);
                }
            }
        });
        nav.ensureFocus();
        nav.ensureFocus();
        assertEquals(new ArrayList<String>(), cap.lines); // taken silently, as asked
        assertEquals(ControlId.structural("beta"), nav.focusedId());
    }

    @Test
    void focusHooksRunOnceOnArrivalAndOnceOnLeaving() {
        final List<String> ran = new ArrayList<String>();
        GraphNavigator nav = new GraphNavigator(new Capture().pipeline);
        nav.attach(new ListScreen("alpha", "beta") {
            @Override
            public void build(GraphBuilder b) {
                for (final String i : items) {
                    NodeVtable vt = new NodeVtable();
                    vt.announcements = Arrays.asList(NodeAnnouncement.of(i));
                    vt.onFocus = new Runnable() {
                        @Override
                        public void run() {
                            ran.add("+" + i);
                        }
                    };
                    vt.onBlur = new Runnable() {
                        @Override
                        public void run() {
                            ran.add("-" + i);
                        }
                    };
                    b.addItem(ControlId.structural(i), vt);
                }
            }
        });
        nav.ensureFocus();
        nav.ensureFocus();
        nav.onAction(NavAction.DOWN);
        nav.ensureFocus();
        nav.attach(null);
        assertEquals(Arrays.asList("+alpha", "-alpha", "+beta", "-beta"), ran);
    }

    @Test
    void theFocusedSubjectIsWhatTheFocusedControlConcerns() {
        GraphNavigator nav = new GraphNavigator(new Capture().pipeline);
        final Object ranger = new Object();
        nav.attach(new ListScreen("plain", "about ranger") {
            @Override
            public void build(GraphBuilder b) {
                for (String i : items) {
                    NodeVtable vt = new NodeVtable();
                    vt.announcements = Arrays.asList(NodeAnnouncement.of(i));
                    vt.subject = i.startsWith("about") ? ranger : null;
                    b.addItem(ControlId.structural(i), vt);
                }
            }
        });
        org.junit.jupiter.api.Assertions.assertNull(nav.focusedSubject()); // nothing focused yet
        nav.ensureFocus();
        org.junit.jupiter.api.Assertions.assertNull(nav.focusedSubject());
        nav.onAction(NavAction.DOWN);
        org.junit.jupiter.api.Assertions.assertSame(ranger, nav.focusedSubject());
        assertEquals(ControlId.structural("about ranger"), nav.focusedNode().id);
    }

    // Three tabs and a content line; opening a tab is remembered as the screen's own state.
    static final class TabbedScreen extends ListScreen {
        final List<String> opened = new ArrayList<String>();
        String open = "Dice";

        TabbedScreen() {
            super("Basics", "Dice", "Rolling");
        }

        @Override
        public void build(GraphBuilder b) {
            b.beginStop("tabs");
            for (final String tab : items) {
                NodeVtable vt = new NodeVtable();
                vt.controlType = wm.core.graph.ControlTypes.TAB;
                vt.announcements = Arrays.asList(NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return tab;
                    }
                }, AnnouncementKinds.LABEL));
                vt.selected = new java.util.function.BooleanSupplier() {
                    @Override
                    public boolean getAsBoolean() {
                        return tab.equals(open);
                    }
                };
                vt.onActivate = new Runnable() {
                    @Override
                    public void run() {
                        open = tab;
                        opened.add(tab);
                    }
                };
                b.addItem(ControlId.structural(tab), vt);
            }
            b.beginStop("content");
            NodeVtable line = new NodeVtable();
            line.announcements = Arrays.asList(NodeAnnouncement.of("about " + open));
            b.addItem(ControlId.structural("content"), line);
        }
    }

    @Test
    void movingOntoAListChoiceOpensItAndItHasNoRoleWord() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        final List<String> opened = new ArrayList<String>();
        nav.attach(new ListScreen("Health", "Speed") {
            @Override
            public void build(GraphBuilder b) {
                for (final String i : items) {
                    NodeVtable vt = new NodeVtable();
                    vt.controlType = wm.core.graph.ControlTypes.CHOICE;
                    vt.announcements = Arrays.asList(NodeAnnouncement.of(i));
                    vt.onActivate = new Runnable() {
                        @Override
                        public void run() {
                            opened.add(i);
                        }
                    };
                    b.addItem(ControlId.structural(i), vt);
                }
            }
        });
        nav.ensureFocus();
        assertTrue(opened.isEmpty()); // landing opens nothing
        nav.onAction(NavAction.DOWN);
        assertEquals(Arrays.asList("Speed"), opened);
        for (String line : cap.lines) {
            assertTrue(!line.contains("choice"), line);
        }
    }

    @Test
    void movingOntoATabOpensItAndNoTabSaysSelected() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        TabbedScreen screen = new TabbedScreen();
        nav.attach(screen);
        nav.ensureFocus();

        // Focus lands on the tab that is open, silently selected; landing opens nothing.
        assertEquals(ControlId.structural("Dice"), nav.focusedId());
        assertTrue(screen.opened.isEmpty());

        // Arrowing onto a tab opens it; it is read as a tab, never as "selected".
        nav.onAction(NavAction.RIGHT);
        assertEquals(Arrays.asList("Rolling"), screen.opened);
        nav.onAction(NavAction.HOME);
        assertEquals(Arrays.asList("Rolling", "Basics"), screen.opened);
        for (String line : cap.lines) {
            assertTrue(!line.contains("selected"), line);
        }

        // The content under it follows, and the tab is not read a second time for the rebuild.
        int said = cap.lines.size();
        nav.ensureFocus();
        assertEquals(said, cap.lines.size());
        nav.onAction(NavAction.NEXT_STOP);
        assertEquals("!about Basics", cap.lines.get(cap.lines.size() - 1));

        // Tab back: lands on the open tab, and landing on it opens nothing again.
        nav.onAction(NavAction.NEXT_STOP);
        assertEquals(ControlId.structural("Basics"), nav.focusedId());
        assertEquals(Arrays.asList("Rolling", "Basics"), screen.opened);
    }

    // Two stops: tabs, then a content list whose nodes carry a generation in
    // their identity, as actor-keyed nodes do when the game rebuilds a page.
    static final class RebuiltScreen extends ListScreen {
        int generation;
        List<String> content = new ArrayList<String>(Arrays.asList("Curses", "Blessings", "Both"));

        RebuiltScreen() {
            super("Modifier", "Keyword");
        }

        @Override
        public void build(GraphBuilder b) {
            b.beginStop("tabs");
            for (String tab : items) {
                NodeVtable vt = new NodeVtable();
                vt.announcements = Arrays.asList(NodeAnnouncement.of(tab));
                b.addItem(ControlId.structural(tab), vt);
            }
            b.beginStop("content");
            for (String line : content) {
                NodeVtable vt = new NodeVtable();
                vt.announcements = Arrays.asList(NodeAnnouncement.of(line));
                b.addItem(ControlId.structural(line + "#" + generation), vt);
            }
        }
    }

    @Test
    void aGroupRebuiltUnderTheFocusKeepsTheFocusInIt() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        RebuiltScreen screen = new RebuiltScreen();
        nav.attach(screen);
        nav.ensureFocus();
        nav.onAction(NavAction.NEXT_STOP);
        nav.onAction(NavAction.DOWN); // on "Blessings"
        assertEquals(ControlId.structural("Blessings#0"), nav.focusedId());

        // The page re-lays every control (a filter button was pressed): none of
        // the old nodes is left. Focus holds its place in the content, not the tab before it.
        screen.generation = 1;
        nav.ensureFocus();
        assertEquals(ControlId.structural("Blessings#1"), nav.focusedId());

        // Rebuilt shorter than the place held: the group's last node.
        screen.generation = 2;
        screen.content = new ArrayList<String>(Arrays.asList("Curses"));
        nav.ensureFocus();
        assertEquals(ControlId.structural("Curses#2"), nav.focusedId());
    }

    @Test
    void losingTheFirstRowOfAGroupLandsOnTheNextRowNotTheGroupBefore() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        RebuiltScreen screen = new RebuiltScreen();
        nav.attach(screen);
        nav.ensureFocus();
        nav.onAction(NavAction.NEXT_STOP); // on "Curses", the first of the content
        screen.content.remove("Curses");
        nav.ensureFocus();
        assertEquals(ControlId.structural("Blessings#0"), nav.focusedId());

        // A row lost further down still falls to the row before it, as ever.
        nav.onAction(NavAction.DOWN); // on "Both"
        screen.content.remove("Both");
        nav.ensureFocus();
        assertEquals(ControlId.structural("Blessings#0"), nav.focusedId());

        // The whole group gone: the nearest survivor before it.
        screen.content.clear();
        nav.ensureFocus();
        assertEquals(ControlId.structural("Keyword"), nav.focusedId());
    }

    @Test
    void moveAnnouncesInterrupting() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        nav.attach(new ListScreen("alpha", "beta"));
        nav.ensureFocus();
        assertTrue(nav.onAction(NavAction.DOWN));
        assertEquals(Arrays.asList("alpha", "!beta"), cap.lines);
    }

    @Test
    void contentChangeUnderFocusAnnouncesTheNewLanding() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        ListScreen screen = new ListScreen("alpha", "beta", "gamma");
        nav.attach(screen);
        nav.ensureFocus();
        nav.onAction(NavAction.END); // on gamma
        cap.lines.clear();

        screen.items.remove("gamma"); // the game yanks the focused row
        nav.ensureFocus();
        assertEquals(Arrays.asList("beta"), cap.lines); // survivor announced once
        nav.ensureFocus();
        assertEquals(Arrays.asList("beta"), cap.lines); // and only once
    }

    @Test
    void livePartSpeaksOnlyTheChange() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        final String[] value = {"off"};
        AccessScreen screen = new AccessScreen() {
            @Override
            public String key() {
                return "live";
            }

            @Override
            public boolean isActive() {
                return true;
            }

            @Override
            public void build(GraphBuilder b) {
                NodeVtable vt = new NodeVtable();
                vt.announcements = Arrays.asList(
                        NodeAnnouncement.of("Power"),
                        new NodeAnnouncement(new Supplier<String>() {
                            @Override
                            public String get() {
                                return value[0];
                            }
                        }, true, AnnouncementKinds.VALUE));
                b.addItem(ControlId.structural("power"), vt);
            }
        };
        nav.attach(screen);
        nav.ensureFocus();
        assertEquals(Arrays.asList("Power, off"), cap.lines);

        value[0] = "on"; // the game flips the state under focus
        nav.ensureFocus();
        assertEquals(Arrays.asList("Power, off", "on"), cap.lines); // just the part
    }

    @Test
    void perScreenStateRestoresOnReturn() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        ListScreen a = new ListScreen("a1", "a2");
        ListScreen b = new ListScreen("b1", "b2");
        nav.attach(a);
        nav.ensureFocus();
        nav.onAction(NavAction.DOWN); // a2

        nav.attach(b);
        nav.ensureFocus(); // b1
        nav.attach(a);
        cap.lines.clear();
        nav.ensureFocus();
        assertEquals(Arrays.asList("a2"), cap.lines); // restored, re-announced once
    }

    @Test
    void typeaheadLandsOnMatchAndArrowsCycleResults() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        nav.attach(new ListScreen("Continue", "Load Game", "License"));
        nav.ensureFocus();
        cap.lines.clear();

        nav.typeChar('l');
        assertEquals(Arrays.asList("!Load Game"), cap.lines);
        assertTrue(nav.searchActive());

        assertTrue(nav.onAction(NavAction.DOWN)); // next result, not a list move
        assertEquals(Arrays.asList("!Load Game", "!License"), cap.lines);

        assertTrue(nav.onAction(NavAction.CANCEL));
        assertEquals("!search cleared", cap.lines.get(cap.lines.size() - 1));
    }

    @Test
    void screenManagerAttachesTopAndDropsClosedState() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        ScreenManager mgr = new ScreenManager(nav, cap.pipeline);
        ListScreen base = new ListScreen("base1", "base2");
        ListScreen modal = new ListScreen("m1", "m2") {
            @Override
            public String key() {
                return "modal";
            }

            @Override
            public int layer() {
                return 10;
            }

            @Override
            public String screenName() {
                return "Modal";
            }
        };
        modal.active = false;
        mgr.register(base);
        mgr.register(modal);

        mgr.tick();
        assertEquals(base, mgr.current());
        nav.onAction(NavAction.DOWN); // base2

        modal.active = true;
        mgr.tick(); // modal covers base
        assertEquals(modal, mgr.current());

        modal.active = false;
        cap.lines.clear();
        mgr.tick(); // base uncovered — state kept, focus restored on base2
        assertEquals(base, mgr.current());
        assertTrue(cap.lines.contains("base2"), "expected base2 restore in " + cap.lines);
    }

    @Test
    void anOccasionBuiltAnewEachFrameButEqualIsTheSameVisit() {
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        ScreenManager mgr = new ScreenManager(nav, cap.pipeline);
        final int[] page = {1};
        mgr.register(new ListScreen("Next") {
            @Override
            public Object occasion() {
                return new String("page " + page[0]);
            }

            @Override
            public String screenName() {
                return "Page " + page[0];
            }
        });
        mgr.tick();
        int said = cap.lines.size();
        mgr.tick();
        mgr.tick();
        assertEquals(said, cap.lines.size());
        page[0] = 2;
        mgr.tick();
        assertTrue(cap.lines.contains("!Page 2"));
    }

    @Test
    void screenWhoseOccasionChangesReopens() {
        // One screen reading two decisions in a row (a blessing pick, then a
        // curse pick): the second is a new screen to the player.
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        ScreenManager mgr = new ScreenManager(nav, cap.pipeline);
        final Object[] occasion = {new Object()};
        ListScreen picks = new ListScreen("first", "confirm") {
            @Override
            public Object occasion() {
                return occasion[0];
            }
        };
        mgr.register(picks);
        mgr.tick();
        nav.onAction(NavAction.DOWN); // confirm

        cap.lines.clear();
        mgr.tick(); // same occasion: nothing to say
        assertTrue(cap.lines.isEmpty(), "expected silence in " + cap.lines);

        occasion[0] = new Object();
        mgr.tick();
        assertEquals("!Test list", cap.lines.get(0));
        assertTrue(cap.lines.contains("first"), "expected a fresh landing on first in " + cap.lines);
    }

    // A field over a fake widget: the test edits it the way the game does.
    static final class FieldScreen extends ListScreen {
        final StringBuilder text = new StringBuilder();
        int caret;

        FieldScreen(String... others) {
            super(others);
        }

        @Override
        public void build(GraphBuilder b) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = wm.core.graph.ControlTypes.TEXT_FIELD;
            vt.announcements = Arrays.asList(
                    NodeAnnouncement.kinded(new Supplier<String>() {
                        @Override
                        public String get() {
                            return "Name";
                        }
                    }, AnnouncementKinds.LABEL),
                    NodeAnnouncement.kinded(new Supplier<String>() {
                        @Override
                        public String get() {
                            return text.length() == 0 ? "blank" : text.toString();
                        }
                    }, AnnouncementKinds.VALUE));
            vt.textField = new wm.core.text.TextField() {
                @Override
                public String text() {
                    return text.toString();
                }

                @Override
                public int caret() {
                    return caret;
                }

                @Override
                public int anchor() {
                    return -1;
                }
            };
            b.addItem(ControlId.structural("field"), vt);
            super.build(b);
        }

        void type(String s) {
            text.insert(caret, s);
            caret += s.length();
        }
    }

    private static void installFieldWording() {
        java.util.Map<String, String> ui = new java.util.HashMap<String, String>();
        ui.put("role.text_field", "text field");
        ui.put("text.blank", "blank");
        ui.put("text.space", "space");
        ui.put("text.capital", "cap {letter}");
        java.util.Map<String, java.util.Map<String, String>> tables =
                new java.util.HashMap<String, java.util.Map<String, String>>();
        tables.put("ui", ui);
        wm.core.loc.Loc.installFallback(tables);
    }

    @Test
    void aFocusedFieldEchoesEditsButNotWhatItHeldOnLanding() {
        installFieldWording();
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        FieldScreen screen = new FieldScreen();
        screen.type("Al");
        nav.attach(screen);
        nav.ensureFocus();
        assertEquals(Arrays.asList("Name, text field, Al"), cap.lines);

        screen.type("f");
        nav.ensureFocus();
        nav.ensureFocus();
        assertEquals(Arrays.asList("Name, text field, Al", "!f"), cap.lines);
    }

    @Test
    void aCaretKeyThatMovesNothingReReadsWhereTheCaretStands() {
        installFieldWording();
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        FieldScreen screen = new FieldScreen();
        screen.type("Al");
        nav.attach(screen);
        nav.ensureFocus();
        cap.lines.clear();

        screen.caret = 0; // Home
        nav.caretKey(wm.core.text.CaretMove.CHAR);
        nav.ensureFocus();
        nav.caretKey(wm.core.text.CaretMove.CHAR); // Left at the start
        nav.ensureFocus();
        nav.ensureFocus(); // the press is read once
        assertEquals(Arrays.asList("!cap A", "!cap A"), cap.lines);
    }

    @Test
    void focusReturningToAFieldTakesItInAgainSilently() {
        installFieldWording();
        Capture cap = new Capture();
        GraphNavigator nav = new GraphNavigator(cap.pipeline);
        FieldScreen screen = new FieldScreen("other");
        nav.attach(screen);
        nav.ensureFocus();
        nav.onAction(NavAction.DOWN);
        nav.ensureFocus();
        screen.type("Bob"); // changed while focus was elsewhere
        nav.onAction(NavAction.UP);
        nav.ensureFocus();
        cap.lines.clear();
        nav.ensureFocus();
        assertEquals(java.util.Collections.<String>emptyList(), cap.lines);
    }

    @Test
    void linesTellLabelsAndValuesAndNotWhatKindOfControlItIs() {
        final NodeVtable vt = new NodeVtable();
        vt.announcements = Arrays.asList(
                NodeAnnouncement.kinded(text("Difficulty"), AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(text("dropdown"), AnnouncementKinds.ROLE),
                NodeAnnouncement.kinded(text("Hero"), AnnouncementKinds.VALUE),
                NodeAnnouncement.kinded(text("unavailable"), AnnouncementKinds.ENABLED));
        GraphNavigator nav = new GraphNavigator(new Capture().pipeline);
        assertTrue(nav.lines().isEmpty());
        nav.attach(new AccessScreen() {
            @Override
            public String key() {
                return "page";
            }

            @Override
            public boolean isActive() {
                return true;
            }

            @Override
            public void build(GraphBuilder b) {
                b.addItem(ControlId.structural("difficulty"), vt);
            }
        });
        nav.ensureFocus();
        assertEquals("[Difficulty, Hero]", nav.lines().values().toString());
    }

    private static Supplier<String> text(final String text) {
        return new Supplier<String>() {
            @Override
            public String get() {
                return text;
            }
        };
    }
}
