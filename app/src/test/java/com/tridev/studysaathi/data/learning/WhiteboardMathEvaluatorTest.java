package com.tridev.studysaathi.data.learning;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WhiteboardMathEvaluatorTest {
    @Test public void solvesBasicAndPrecedenceExpressions() {
        assertEquals("4", WhiteboardMathEvaluator.evaluate("2+2"));
        assertEquals("14", WhiteboardMathEvaluator.evaluate("2+3×4="));
        assertEquals("20", WhiteboardMathEvaluator.evaluate("(2+3)*4"));
    }
    @Test public void rejectsUnsafeOrInvalidInput() {
        assertEquals("", WhiteboardMathEvaluator.evaluate("solve 2+2"));
        assertEquals("", WhiteboardMathEvaluator.evaluate("8/0"));
    }
    @Test public void handlesDevanagariScientificAndLinearMath() {
        assertEquals("3", WhiteboardMathEvaluator.evaluate("१+२"));
        assertEquals("8", WhiteboardMathEvaluator.evaluate("2^3"));
        assertEquals("4", WhiteboardMathEvaluator.evaluate("√16"));
        assertEquals("x = 4", WhiteboardMathEvaluator.evaluate("2x+3=11"));
        assertEquals("-4", WhiteboardMathEvaluator.evaluate("-2^2"));
        assertEquals("0.25", WhiteboardMathEvaluator.evaluate("25%"));
    }
    @Test public void avoidsRoundingAndAmbiguousInput() {
        assertEquals("9007199254740993",WhiteboardMathEvaluator.evaluate("9007199254740992+1"));
        assertEquals("0.000000001",WhiteboardMathEvaluator.evaluate("0.000000001+0"));
        assertEquals("",WhiteboardMathEvaluator.evaluate("1 2"));
        assertEquals("",WhiteboardMathEvaluator.evaluate("x*x=4"));
        assertEquals("",WhiteboardMathEvaluator.evaluate("1/0"));
        assertEquals("",WhiteboardMathEvaluator.evaluate("2^1000000"));
    }
}
