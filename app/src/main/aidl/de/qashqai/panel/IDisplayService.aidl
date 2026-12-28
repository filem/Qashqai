package de.qashqai.panel;

import android.view.MotionEvent;
import android.view.Surface;

interface IDisplayService {
    int create(in Surface surface, int width, int height, int dpi) = 1;
    void setSurface(in Surface surface) = 2;
    void resize(int width, int height, int dpi) = 3;
    String launch(String component) = 4;
    void touch(in MotionEvent event) = 5;
    void back() = 6;
    void release() = 7;
    void destroy() = 16777114;
}
