package dev.youssef.mdview.input;

import org.jline.terminal.MouseEvent;

public sealed interface InputEvent {
    record Key(String name, int code) implements InputEvent {}

    record Mouse(MouseEvent event) implements InputEvent {}
}
