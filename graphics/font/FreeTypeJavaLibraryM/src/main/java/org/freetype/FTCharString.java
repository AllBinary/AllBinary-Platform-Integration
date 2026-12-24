/*
 * Java port of parts of the FreeType 2 font engine.
 *
 * Portions of this software are copyright (c) 1996-2026 The FreeType
 * Project (https://freetype.org).  All rights reserved.
 *
 * Used, modified and distributed under the terms of the FreeType project
 * license, docs/FTL.TXT.
 */
package org.freetype;

/** Interpreter for one type 2 charstring. */
class FTCharString {

    private static final int STACK_SIZE = 513;
    private static final int MAX_DEPTH = 10;
    /** Damaged subroutines can call each other so often that a glyph would take minutes. */
    private static final int MAX_OPERATORS = 500000;

    final FTOutline outline = new FTOutline();

    boolean hasWidth;
    int width;

    private final FTStream stream;
    private final FTCffIndex globalSubrs;
    private final FTCffIndex localSubrs;

    private final int[] stack = new int[FTCharString.STACK_SIZE];
    private final int[] storage = new int[32];
    private int count;
    private int hintCount;
    private int operators;
    private boolean widthParsed;
    private boolean ended;

    private int x;
    private int y;
    private int startX;
    private int startY;
    private boolean open;
    private int contourStart;

    FTCharString(final FTStream stream, final FTCffIndex globalSubrs, final FTCffIndex localSubrs) {
        this.stream = stream;
        this.globalSubrs = globalSubrs;
        this.localSubrs = localSubrs;
    }

    private void addPoint(final int px, final int py, final int tag) {
        this.outline.addPoint(FTCalc.mulFix(px, 0x400) >> 10, FTCalc.mulFix(py, 0x400) >> 10, tag);
    }

    private void beginPath() {
        if (!this.open) {
            this.open = true;
            this.contourStart = this.outline.numPoints;
            this.startX = this.x;
            this.startY = this.y;
            this.addPoint(this.x, this.y, FTOutline.TAG_ON);
        }
    }

    private void closePath() {
        if (!this.open) {
            return;
        }
        if (FTCharString.isLine(this.x, this.y, this.startX, this.startY)) {
            // The current point stays at the last point of the charstring.
            this.addPoint(this.startX, this.startY, FTOutline.TAG_ON);
        }
        this.open = false;
        int last = this.outline.numPoints - 1;
        if (last > 0 && this.outline.tags[last] == FTOutline.TAG_ON
            && this.outline.x[last] == this.outline.x[this.contourStart]
            && this.outline.y[last] == this.outline.y[this.contourStart]) {
            last--;
        }
        if (last <= this.contourStart) {
            this.outline.numPoints = this.contourStart;
        } else {
            this.outline.numPoints = last + 1;
            this.outline.addContour(last);
        }
    }

    void finish() {
        this.closePath();
    }

    private void moveBy(final int dx, final int dy) {
        this.closePath();
        this.x += dx;
        this.y += dy;
    }

    /** Lines that are too short for the precision of the outline are left out. */
    private static boolean isLine(final int fromX, final int fromY, final int toX, final int toY) {
        return FTCalc.mulFix(fromX, 0x400) != FTCalc.mulFix(toX, 0x400)
            || FTCalc.mulFix(fromY, 0x400) != FTCalc.mulFix(toY, 0x400);
    }

    private void lineBy(final int dx, final int dy) {
        if (dx == 0 && dy == 0) {
            return;
        }
        this.beginPath();
        final int fromX = this.x;
        final int fromY = this.y;
        this.x += dx;
        this.y += dy;
        if (FTCharString.isLine(fromX, fromY, this.x, this.y)) {
            this.addPoint(this.x, this.y, FTOutline.TAG_ON);
        }
    }

    private void curveBy(final int dx1, final int dy1, final int dx2, final int dy2, final int dx3, final int dy3) {
        this.beginPath();
        final int x1 = this.x + dx1;
        final int y1 = this.y + dy1;
        final int x2 = x1 + dx2;
        final int y2 = y1 + dy2;
        this.x = x2 + dx3;
        this.y = y2 + dy3;
        this.addPoint(x1, y1, FTOutline.TAG_CUBIC);
        this.addPoint(x2, y2, FTOutline.TAG_CUBIC);
        this.addPoint(this.x, this.y, FTOutline.TAG_ON);
    }

    private void push(final int value) throws FTException {
        if (this.count >= FTCharString.STACK_SIZE) {
            throw new FTException("Charstring stack overflow");
        }
        this.stack[this.count] = value;
        this.count++;
    }

    private int pop() {
        if (this.count == 0) {
            return 0;
        }
        this.count--;
        return this.stack[this.count];
    }

    /** The first operator that clears the stack can have the width as an additional first operand. */
    private void parseWidth(final boolean present) {
        if (!this.widthParsed) {
            this.widthParsed = true;
            if (present) {
                this.hasWidth = true;
                this.width = this.stack[0];
                this.count--;
                System.arraycopy(this.stack, 1, this.stack, 0, this.count);
            }
        }
    }

    private void hints() {
        this.parseWidth((this.count & 1) != 0);
        this.hintCount += this.count >> 1;
        this.count = 0;
    }

    private void callSubr(final FTCffIndex subrs, final int depth) throws FTException {
        int index = this.pop() >> 16;
        if (subrs == null || depth >= FTCharString.MAX_DEPTH) {
            throw new FTException("Charstring calls an invalid subroutine");
        }
        if (subrs.count < 1240) {
            index += 107;
        } else if (subrs.count < 33900) {
            index += 1131;
        } else {
            index += 32768;
        }
        if (index < 0 || index >= subrs.count) {
            throw new FTException("Charstring calls an invalid subroutine");
        }
        this.run(subrs.start(index), subrs.start(index + 1), depth + 1);
    }

    void run(final int start, final int end, final int depth) throws FTException {
        int position = start;
        while (position < end && !this.ended) {
            final int op = this.stream.u8(position);
            position++;
            this.operators++;
            if (this.operators > FTCharString.MAX_OPERATORS) {
                throw new FTException("Glyph has too many operators");
            }
            if (op >= 32 || op == 28) {
                if (op == 28) {
                    this.push(this.stream.s16(position) << 16);
                    position += 2;
                } else if (op <= 246) {
                    this.push((op - 139) << 16);
                } else if (op <= 250) {
                    this.push(((op - 247) * 256 + this.stream.u8(position) + 108) << 16);
                    position++;
                } else if (op <= 254) {
                    this.push((-(op - 251) * 256 - this.stream.u8(position) - 108) << 16);
                    position++;
                } else {
                    this.push(this.stream.s32(position));
                    position += 4;
                }
            } else if (op == 10) {
                this.callSubr(this.localSubrs, depth);
            } else if (op == 29) {
                this.callSubr(this.globalSubrs, depth);
            } else if (op == 11) {
                return;
            } else if (op == 19 || op == 20) {
                this.hints();
                position += (this.hintCount + 7) >> 3;
            } else if (op == 12) {
                this.escape(this.stream.u8(position));
                position++;
            } else {
                this.operator(op);
            }
        }
    }

    private void operator(final int op) throws FTException {
        if (op == 1 || op == 3 || op == 18 || op == 23) {
            this.hints();
        } else if (op == 21) {
            this.parseWidth(this.count > 2);
            final int dy = this.pop();
            this.moveBy(this.pop(), dy);
        } else if (op == 22) {
            this.parseWidth(this.count > 1);
            this.moveBy(this.pop(), 0);
        } else if (op == 4) {
            this.parseWidth(this.count > 1);
            this.moveBy(0, this.pop());
        } else if (op == 5) {
            this.lines(0, this.count);
        } else if (op == 6 || op == 7) {
            boolean horizontal = op == 6;
            for (int index = 0; index < this.count; index++) {
                this.lineBy(horizontal ? this.stack[index] : 0, horizontal ? 0 : this.stack[index]);
                horizontal = !horizontal;
            }
        } else if (op == 8) {
            this.curves(0, this.count);
        } else if (op == 24) {
            final int next = this.curves(0, this.count - 2);
            this.lines(next, this.count);
        } else if (op == 25) {
            final int next = this.lines(0, this.count - 6);
            this.curves(next, this.count);
        } else if (op == 26 || op == 27) {
            this.straightCurves(op == 26);
        } else if (op == 30 || op == 31) {
            this.alternatingCurves(op == 31);
        } else if (op == 14) {
            this.endChar();
        }
        this.count = 0;
    }

    private void endChar() throws FTException {
        this.parseWidth(this.count == 1 || this.count == 5);
        if (this.count >= 4) {
            throw new FTException("Charstrings with accented character composition are not supported");
        }
        this.closePath();
        this.ended = true;
    }

    private int lines(final int first, final int end) {
        int index = first;
        while (index + 2 <= end) {
            this.lineBy(this.stack[index], this.stack[index + 1]);
            index += 2;
        }
        return index;
    }

    private int curves(final int first, final int end) {
        int index = first;
        while (index + 6 <= end) {
            this.curveBy(this.stack[index], this.stack[index + 1], this.stack[index + 2],
                this.stack[index + 3], this.stack[index + 4], this.stack[index + 5]);
            index += 6;
        }
        return index;
    }

    private void straightCurves(final boolean vertical) {
        int index = 0;
        int extra = 0;
        if ((this.count & 1) != 0) {
            extra = this.stack[0];
            index = 1;
        }
        while (index + 4 <= this.count) {
            final int d1 = this.stack[index];
            final int d2 = this.stack[index + 1];
            final int d3 = this.stack[index + 2];
            final int d4 = this.stack[index + 3];
            if (vertical) {
                this.curveBy(extra, d1, d2, d3, 0, d4);
            } else {
                this.curveBy(d1, extra, d2, d3, d4, 0);
            }
            extra = 0;
            index += 4;
        }
    }

    private void alternatingCurves(final boolean startHorizontal) {
        boolean horizontal = startHorizontal;
        int index = 0;
        while (index + 4 <= this.count) {
            final int d1 = this.stack[index];
            final int d2 = this.stack[index + 1];
            final int d3 = this.stack[index + 2];
            final int d4 = this.stack[index + 3];
            final int last = this.count - index == 5 ? this.stack[index + 4] : 0;
            if (horizontal) {
                this.curveBy(d1, 0, d2, d3, last, d4);
            } else {
                this.curveBy(0, d1, d2, d3, d4, last);
            }
            horizontal = !horizontal;
            index += 4;
        }
    }

    private void escape(final int op) throws FTException {
        if (op >= 34 && op <= 37) {
            this.flex(op);
            this.count = 0;
            return;
        }
        final int b = this.pop();
        if (op == 5) {
            this.push(b == 0 ? 0x10000 : 0);
        } else if (op == 9) {
            this.push(Math.abs(b));
        } else if (op == 14) {
            this.push(-b);
        } else if (op == 18) {
            return;
        } else if (op == 21) {
            final int index = b >> 16;
            this.push(index >= 0 && index < this.storage.length ? this.storage[index] : 0);
        } else if (op == 23) {
            // The result only has to be in the range of 0 to 1.
            this.push(0x8000);
        } else if (op == 26) {
            this.push((int) Math.floor(Math.sqrt(Math.max(b, 0) / 65536.0) * 65536.0));
        } else if (op == 27) {
            this.push(b);
            this.push(b);
        } else if (op == 29) {
            final int index = Math.max(b >> 16, 0);
            this.push(index < this.count ? this.stack[this.count - 1 - index] : 0);
        } else {
            this.escapePair(op, b);
        }
    }

    private void escapePair(final int op, final int b) throws FTException {
        final int a = this.pop();
        if (op == 3) {
            this.push(a != 0 && b != 0 ? 0x10000 : 0);
        } else if (op == 4) {
            this.push(a != 0 || b != 0 ? 0x10000 : 0);
        } else if (op == 10) {
            this.push(a + b);
        } else if (op == 11) {
            this.push(a - b);
        } else if (op == 12) {
            this.push(FTCalc.divFix(a, b));
        } else if (op == 15) {
            this.push(a == b ? 0x10000 : 0);
        } else if (op == 20) {
            final int index = b >> 16;
            if (index >= 0 && index < this.storage.length) {
                this.storage[index] = a;
            }
        } else if (op == 22) {
            final int s2 = this.pop();
            final int s1 = this.pop();
            this.push(a <= b ? s1 : s2);
        } else if (op == 24) {
            this.push(FTCalc.mulFix(a, b));
        } else if (op == 28) {
            this.push(b);
            this.push(a);
        } else if (op == 30) {
            this.roll(a >> 16, b >> 16);
        } else {
            this.count = 0;
        }
    }

    private void roll(final int size, final int shift) {
        if (size <= 0 || size > this.count) {
            return;
        }
        final int first = this.count - size;
        final int[] values = new int[size];
        System.arraycopy(this.stack, first, values, 0, size);
        for (int index = 0; index < size; index++) {
            int target = (index + shift) % size;
            if (target < 0) {
                target += size;
            }
            this.stack[first + target] = values[index];
        }
    }

    private void flex(final int op) {
        final int[] s = this.stack;
        for (int index = this.count; index < 13; index++) {
            s[index] = 0;
        }
        if (op == 35) {
            this.curveBy(s[0], s[1], s[2], s[3], s[4], s[5]);
            this.curveBy(s[6], s[7], s[8], s[9], s[10], s[11]);
        } else if (op == 34) {
            this.curveBy(s[0], 0, s[1], s[2], s[3], 0);
            this.curveBy(s[4], 0, s[5], -s[2], s[6], 0);
        } else if (op == 36) {
            this.curveBy(s[0], s[1], s[2], s[3], s[4], 0);
            this.curveBy(s[5], 0, s[6], s[7], s[8], -(s[1] + s[3] + s[7]));
        } else {
            final int dx = s[0] + s[2] + s[4] + s[6] + s[8];
            final int dy = s[1] + s[3] + s[5] + s[7] + s[9];
            this.curveBy(s[0], s[1], s[2], s[3], s[4], s[5]);
            if (Math.abs(dx) > Math.abs(dy)) {
                this.curveBy(s[6], s[7], s[8], s[9], s[10], -dy);
            } else {
                this.curveBy(s[6], s[7], s[8], s[9], -dx, s[10]);
            }
        }
    }
}
