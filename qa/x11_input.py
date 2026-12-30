"""Mouse and keyboard for the vanilla client, which has no test driver in it.

Usage: python3 -I qa/x11_input.py :DISPLAY <action> ...

Actions: left-click, right-click, move:X,Y (pixels of the display), key:NAME (an X keysym such as Escape or Return),
hold:NAME and release:NAME for a key that stays down, type:TEXT, wait:SECONDS. Refuses any display below :120, so
it can only ever reach a test client's Xvfb.
"""
import ctypes
import sys
import time

# Keys whose name isn't the character on them, on an American keyboard.
PLAIN = {" ": "space", "-": "minus", "/": "slash"}
WITH_SHIFT = {"_": "minus", "#": "3", ":": "semicolon"}

display_name, *actions = sys.argv[1:]
if int(display_name.lstrip(":")) < 120:
    raise SystemExit("not a test display")

x11 = ctypes.CDLL("libX11.so.6")
xtst = ctypes.CDLL("libXtst.so.6")
x11.XOpenDisplay.restype = ctypes.c_void_p
x11.XStringToKeysym.restype = ctypes.c_ulong
x11.XKeysymToKeycode.argtypes = [ctypes.c_void_p, ctypes.c_ulong]
x11.XKeysymToKeycode.restype = ctypes.c_ubyte
x11.XFlush.argtypes = [ctypes.c_void_p]
xtst.XTestFakeKeyEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]
xtst.XTestFakeButtonEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]
xtst.XTestFakeMotionEvent.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_int, ctypes.c_int, ctypes.c_ulong]
display = x11.XOpenDisplay(display_name.encode())
if not display:
    raise SystemExit(f"can't open {display_name}")


def send(function, code):
    for pressed in (1, 0):
        function(display, code, pressed, 0)
        x11.XFlush(display)
        time.sleep(0.08)


def keycode(keysym):
    return x11.XKeysymToKeycode(display, x11.XStringToKeysym(keysym.encode()))


def press(keysym):
    send(xtst.XTestFakeKeyEvent, keycode(keysym))


def press_with_shift(keysym):
    xtst.XTestFakeKeyEvent(display, keycode("Shift_L"), 1, 0)
    press(keysym)
    xtst.XTestFakeKeyEvent(display, keycode("Shift_L"), 0, 0)
    x11.XFlush(display)


for action in actions:
    if action == "left-click":
        send(xtst.XTestFakeButtonEvent, 1)
    elif action == "right-click":
        send(xtst.XTestFakeButtonEvent, 3)
    elif action.startswith("move:"):
        x, y = map(int, action[5:].split(","))
        # In two steps, because a client ignores an event that doesn't move the pointer.
        for offset in (1, 0):
            xtst.XTestFakeMotionEvent(display, -1, x + offset, y, 0)
            x11.XFlush(display)
            time.sleep(0.05)
    elif action.startswith(("hold:", "release:")):
        verb, keysym = action.split(":", 1)
        xtst.XTestFakeKeyEvent(display, keycode(keysym), verb == "hold", 0)
        x11.XFlush(display)
    elif action.startswith("wait:"):
        time.sleep(float(action[5:]))
    elif action.startswith("key:"):
        press(action[4:])
    elif action.startswith("type:"):
        for character in action[5:]:
            if character in WITH_SHIFT:
                press_with_shift(WITH_SHIFT[character])
            else:
                press(PLAIN.get(character, character))
    time.sleep(0.3)
