package lpctools.lpcfymasaapi.interfaces;

public interface ButtonBaseProvider {
    void addButtons(int x, int y, int labelWidth, int configWidth, ButtonConsumer consumer);
}
