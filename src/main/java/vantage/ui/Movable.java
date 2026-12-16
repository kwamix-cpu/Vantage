package vantage.ui;

/** Something the owner can drag to a new place while editing the menu (a HUD tile): its group and its key in it. */
public interface Movable {
    String moveGroup();

    String moveKey();
}
