package dev.aether.ui;

import dev.aether.render.Rect;

/** The shell supplies popup and modal layers above the current screen. */
public interface PopupHost {

    void showPopup(Widget popup);

    void closePopup();

    Widget popup();

    Rect viewport();

    void showModal(Modal modal);

    void closeModal();

    Modal modal();
}
