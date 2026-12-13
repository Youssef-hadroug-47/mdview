package dev.youssef.mdview.input;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.jline.terminal.MouseEvent;
import org.jline.utils.NonBlockingReader;
import org.junit.jupiter.api.Test;

class InputDecoderTest {

    @Test
    void decodesArrowKeys() throws IOException {
        InputEvent event = read("\u001b[A");

        assertThat(event).isInstanceOf(InputEvent.Key.class);
        assertThat(((InputEvent.Key) event).name()).isEqualTo("up");
    }

    @Test
    void decodesShiftArrows() throws IOException {
        InputEvent left = read("\u001b[1;2D");
        InputEvent right = read("\u001b[1;2C");

        assertThat(((InputEvent.Key) left).name()).isEqualTo("shift-left");
        assertThat(((InputEvent.Key) right).name()).isEqualTo("shift-right");
    }

    @Test
    void decodesCtrlAndAltArrows() throws IOException {
        InputEvent ctrl = read("\u001b[1;5A");
        InputEvent alt = read("\u001b[1;3B");

        assertThat(((InputEvent.Key) ctrl).name()).isEqualTo("ctrl-up");
        assertThat(((InputEvent.Key) alt).name()).isEqualTo("alt-down");
    }

    @Test
    void decodesF2FromSs3() throws IOException {
        InputEvent event = read("\u001bOQ");

        assertThat(event).isInstanceOf(InputEvent.Key.class);
        assertThat(((InputEvent.Key) event).name()).isEqualTo("f2");
    }

    @Test
    void decodesSgrMousePress() throws IOException {
        InputEvent event = read("\u001b[<0;10;5M");

        assertThat(event).isInstanceOf(InputEvent.Mouse.class);
        MouseEvent mouse = ((InputEvent.Mouse) event).event();
        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Pressed);
        assertThat(mouse.getButton()).isEqualTo(MouseEvent.Button.Button1);
        assertThat(mouse.getX()).isEqualTo(9);
        assertThat(mouse.getY()).isEqualTo(4);
    }

    @Test
    void decodesSgrMouseDrag() throws IOException {
        InputEvent event = read("\u001b[<32;11;6M");

        MouseEvent mouse = ((InputEvent.Mouse) event).event();
        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Dragged);
    }

    @Test
    void decodesSgrMouseRelease() throws IOException {
        InputEvent event = read("\u001b[<0;12;7m");

        MouseEvent mouse = ((InputEvent.Mouse) event).event();
        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Released);
    }

    @Test
    void decodesWheelUp() throws IOException {
        InputEvent event = read("\u001b[<64;10;5M");

        MouseEvent mouse = ((InputEvent.Mouse) event).event();
        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Wheel);
        assertThat(mouse.getButton()).isEqualTo(MouseEvent.Button.WheelUp);
    }

    @Test
    void decodesWheelDownWithShiftModifier() throws IOException {
        InputEvent event = read("\u001b[<69;10;5M");

        MouseEvent mouse = ((InputEvent.Mouse) event).event();
        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Wheel);
        assertThat(mouse.getButton()).isEqualTo(MouseEvent.Button.WheelDown);
        assertThat(mouse.getModifiers()).contains(MouseEvent.Modifier.Shift);
    }

    @Test
    void decodesLegacyX10Press() throws IOException {
        MouseEvent mouse = x10(0, 5, 3);

        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Pressed);
        assertThat(mouse.getButton()).isEqualTo(MouseEvent.Button.Button1);
        assertThat(mouse.getX()).isEqualTo(4);
        assertThat(mouse.getY()).isEqualTo(2);
    }

    @Test
    void decodesLegacyX10DragAsDragged() throws IOException {
        MouseEvent mouse = x10(32, 9, 3);

        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Dragged);
        assertThat(mouse.getButton()).isEqualTo(MouseEvent.Button.Button1);
        assertThat(mouse.getX()).isEqualTo(8);
    }

    @Test
    void decodesLegacyX10Release() throws IOException {
        MouseEvent mouse = x10(3, 9, 3);

        assertThat(mouse.getType()).isEqualTo(MouseEvent.Type.Released);
    }

    @Test
    void decodesLegacyX10CtrlClickAndWheel() throws IOException {
        MouseEvent ctrl = x10(16, 2, 2);
        MouseEvent wheel = x10(65, 2, 2);

        assertThat(ctrl.getType()).isEqualTo(MouseEvent.Type.Pressed);
        assertThat(ctrl.getModifiers()).contains(MouseEvent.Modifier.Control);
        assertThat(wheel.getType()).isEqualTo(MouseEvent.Type.Wheel);
        assertThat(wheel.getButton()).isEqualTo(MouseEvent.Button.WheelDown);
    }

    @Test
    void returnsNullOnTimeout() throws IOException {
        assertThat(InputDecoder.read(new QueueReader(""), 1)).isNull();
    }

    private InputEvent read(String sequence) throws IOException {
        return InputDecoder.read(new QueueReader(sequence), 1);
    }

    private MouseEvent x10(int flags, int column, int row) throws IOException {
        String sequence = "\u001b[M" + (char) (flags + 32) + (char) (column + 32) + (char) (row + 32);
        InputEvent event = read(sequence);
        assertThat(event).isInstanceOf(InputEvent.Mouse.class);
        return ((InputEvent.Mouse) event).event();
    }

    private static final class QueueReader extends NonBlockingReader {
        private final String input;
        private int index;

        private QueueReader(String input) {
            this.input = input;
        }

        @Override
        protected int read(long timeout, boolean isPeek) {
            if (index >= input.length()) {
                return READ_EXPIRED;
            }
            char c = input.charAt(index);
            if (!isPeek) {
                index++;
            }
            return c;
        }

        @Override
        public int readBuffered(char[] buffer, int offset, int length, long timeout) {
            int count = 0;
            while (count < length) {
                int c = read(timeout, false);
                if (c < 0) {
                    break;
                }
                buffer[offset + count] = (char) c;
                count++;
            }
            return count;
        }
    }
}
