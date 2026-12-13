package dev.youssef.mdview.input;

import java.io.IOException;
import java.util.EnumSet;
import org.jline.terminal.MouseEvent;
import org.jline.utils.NonBlockingReader;

public final class InputDecoder {
    private InputDecoder() {}

    public static InputEvent read(NonBlockingReader reader, long timeoutMillis) throws IOException {
        int first = reader.read(timeoutMillis);
        if (first == NonBlockingReader.READ_EXPIRED) {
            return null;
        }
        if (first == NonBlockingReader.EOF) {
            return new InputEvent.Key("eof", -1);
        }

        if (first == 27) {
            return escape(reader);
        }
        if (first == 127 || first == 8) {
            return new InputEvent.Key("backspace", first);
        }
        if (first == 9) {
            return new InputEvent.Key("tab", first);
        }
        if (first == 13 || first == 10) {
            return new InputEvent.Key("enter", first);
        }
        if (first == 3) {
            return new InputEvent.Key("ctrl-c", first);
        }
        if (first == 4) {
            return new InputEvent.Key("ctrl-d", first);
        }
        if (first == 21) {
            return new InputEvent.Key("ctrl-u", first);
        }
        if (first < 32) {
            return new InputEvent.Key("ctrl-" + (char) ('a' + first - 1), first);
        }
        return new InputEvent.Key(String.valueOf((char) first), first);
    }

    private static InputEvent escape(NonBlockingReader reader) throws IOException {
        int second = reader.read(25);
        if (second == NonBlockingReader.READ_EXPIRED || second == NonBlockingReader.EOF) {
            return new InputEvent.Key("escape", 27);
        }
        if (second == '[') {
            return csi(reader);
        }
        if (second == 'O') {
            int third = reader.read(25);
            if (third == NonBlockingReader.READ_EXPIRED || third == NonBlockingReader.EOF) {
                return new InputEvent.Key("escape", 27);
            }
            return switch (third) {
                case 'A' -> new InputEvent.Key("up", third);
                case 'B' -> new InputEvent.Key("down", third);
                case 'C' -> new InputEvent.Key("right", third);
                case 'D' -> new InputEvent.Key("left", third);
                case 'H' -> new InputEvent.Key("home", third);
                case 'F' -> new InputEvent.Key("end", third);
                case 'P' -> new InputEvent.Key("f1", third);
                case 'Q' -> new InputEvent.Key("f2", third);
                case 'R' -> new InputEvent.Key("f3", third);
                case 'S' -> new InputEvent.Key("f4", third);
                default -> new InputEvent.Key("ss3", third);
            };
        }
        return new InputEvent.Key("alt-" + (char) second, second);
    }

    private static InputEvent csi(NonBlockingReader reader) throws IOException {
        StringBuilder sequence = new StringBuilder();
        while (sequence.length() < 32) {
            int next = reader.read(25);
            if (next == NonBlockingReader.READ_EXPIRED || next == NonBlockingReader.EOF) {
                break;
            }
            char ch = (char) next;
            sequence.append(ch);
            if (ch >= '@' && ch <= '~') {
                break;
            }
        }

        String seq = sequence.toString();
        if (seq.isEmpty()) {
            return new InputEvent.Key("escape", 27);
        }
        if (seq.charAt(0) == '<' && (seq.endsWith("M") || seq.endsWith("m"))) {
            MouseEvent event = parseSgrMouse(seq);
            if (event != null) {
                return new InputEvent.Mouse(event);
            }
        }
        String modifiedArrow = modifiedArrow(seq);
        if (modifiedArrow != null) {
            return new InputEvent.Key(modifiedArrow, 0);
        }
        if (seq.equals("M")) {
            StringBuilder body = new StringBuilder();
            for (int i = 0; i < 3; i++) {
                int next = reader.read(25);
                if (next == NonBlockingReader.READ_EXPIRED || next == NonBlockingReader.EOF) {
                    break;
                }
                body.append((char) next);
            }
            MouseEvent event = parseX10Mouse(body.toString());
            if (event != null) {
                return new InputEvent.Mouse(event);
            }
        }

        return switch (seq) {
            case "A" -> new InputEvent.Key("up", 'A');
            case "B" -> new InputEvent.Key("down", 'B');
            case "C" -> new InputEvent.Key("right", 'C');
            case "D" -> new InputEvent.Key("left", 'D');
            case "H", "1~", "7~" -> new InputEvent.Key("home", 'H');
            case "F", "4~", "8~" -> new InputEvent.Key("end", 'F');
            case "Z" -> new InputEvent.Key("shift-tab", 'Z');
            case "2~" -> new InputEvent.Key("insert", '2');
            case "3~" -> new InputEvent.Key("delete", '3');
            case "5~" -> new InputEvent.Key("page-up", '5');
            case "6~" -> new InputEvent.Key("page-down", '6');
            case "11~" -> new InputEvent.Key("f1", '1');
            case "12~" -> new InputEvent.Key("f2", '2');
            case "13~" -> new InputEvent.Key("f3", '3');
            case "14~" -> new InputEvent.Key("f4", '4');
            default -> new InputEvent.Key("csi-" + seq, 0);
        };
    }

    private static String modifiedArrow(String seq) {
        if (!seq.startsWith("1;") || seq.length() < 4) {
            return null;
        }
        char key = seq.charAt(seq.length() - 1);
        if ("ABCDHF".indexOf(key) < 0) {
            return null;
        }
        int modifier;
        try {
            modifier = Integer.parseInt(seq.substring(2, seq.length() - 1));
        } catch (NumberFormatException e) {
            return null;
        }
        String prefix = switch (modifier) {
            case 2 -> "shift-";
            case 3 -> "alt-";
            case 4 -> "shift-alt-";
            case 5 -> "ctrl-";
            case 6 -> "shift-ctrl-";
            case 7 -> "alt-ctrl-";
            case 8 -> "shift-alt-ctrl-";
            default -> null;
        };
        if (prefix == null) {
            return null;
        }
        String name = switch (key) {
            case 'A' -> "up";
            case 'B' -> "down";
            case 'C' -> "right";
            case 'D' -> "left";
            case 'H' -> "home";
            default -> "end";
        };
        return prefix + name;
    }

    private static MouseEvent parseSgrMouse(String seq) {
        String body = seq.substring(1, seq.length() - 1);
        String[] parts = body.split(";");
        if (parts.length != 3) {
            return null;
        }
        try {
            int flags = Integer.parseInt(parts[0]);
            int x = Integer.parseInt(parts[1]);
            int y = Integer.parseInt(parts[2]);
            return mouseEvent(flags, x, y, seq.endsWith("m"));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Legacy X10/normal mouse report ({@code ESC [ M Cb Cx Cy}), used by terminals and multiplexers
     * without SGR (1006) support such as GNU screen 4.x. The low two button bits equal 3 for a release,
     * and bits 4/8/16/32/64 carry the same modifier, motion and wheel flags as SGR reports.
     */
    private static MouseEvent parseX10Mouse(String body) {
        if (body.length() < 3) {
            return null;
        }
        int flags = body.charAt(0) - 32;
        int x = body.charAt(1) - 32;
        int y = body.charAt(2) - 32;
        if (flags < 0 || x < 1 || y < 1) {
            return null;
        }
        boolean release = (flags & 64) == 0 && (flags & 3) == 3;
        return mouseEvent(flags, x, y, release);
    }

    private static MouseEvent mouseEvent(int flags, int x, int y, boolean release) {
        MouseEvent.Type type;
        MouseEvent.Button button;
        if ((flags & 64) != 0) {
            type = MouseEvent.Type.Wheel;
            button = (flags & 1) == 0 ? MouseEvent.Button.WheelUp : MouseEvent.Button.WheelDown;
        } else {
            if (release) {
                type = MouseEvent.Type.Released;
            } else if ((flags & 32) != 0) {
                type = MouseEvent.Type.Dragged;
            } else {
                type = MouseEvent.Type.Pressed;
            }
            button = switch (flags & 3) {
                case 0 -> MouseEvent.Button.Button1;
                case 1 -> MouseEvent.Button.Button2;
                case 2 -> MouseEvent.Button.Button3;
                default -> MouseEvent.Button.NoButton;
            };
        }
        EnumSet<MouseEvent.Modifier> modifiers = EnumSet.noneOf(MouseEvent.Modifier.class);
        if ((flags & 4) != 0) {
            modifiers.add(MouseEvent.Modifier.Shift);
        }
        if ((flags & 8) != 0) {
            modifiers.add(MouseEvent.Modifier.Alt);
        }
        if ((flags & 16) != 0) {
            modifiers.add(MouseEvent.Modifier.Control);
        }
        return new MouseEvent(type, button, modifiers, Math.max(0, x - 1), Math.max(0, y - 1));
    }
}
