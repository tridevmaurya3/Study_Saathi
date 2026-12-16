package com.tridev.studysaathi.data.learning;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Bounded decimal arithmetic and linear equations; unsupported notation goes to the tutor. */
public final class WhiteboardMathEvaluator {
    private static final MathContext MC = new MathContext(34, RoundingMode.HALF_EVEN);
    private WhiteboardMathEvaluator() {}
    public static String normalize(String input) {
        if (input == null) return "";
        StringBuilder out = new StringBuilder();
        String value = input.trim().replace('×','*').replace('÷','/').replace('−','-')
                .replace("²","^2").replace("³","^3").replace("π","pi");
        // Whitespace between two numbers is ambiguous, not concatenation.
        if (value.matches("(?s).*\\p{Nd}\\s+\\p{Nd}.*")) return value;
        for (int i=0;i<value.length();i++) {
            char c=value.charAt(i);
            if (Character.isWhitespace(c)) continue;
            int digit=Character.digit(c,10);
            out.append(digit>=0 ? (char)('0'+digit) : c);
        }
        return out.toString();
    }
    public static String evaluate(String input) {
        String s=normalize(input);
        if (s.isEmpty() || s.length()>180 || !s.matches("[0-9.x+\\-*/()^%=√]+")) return "";
        try {
            if (s.endsWith("=")) s=s.substring(0,s.length()-1);
            int eq=s.indexOf('=');
            if (eq>=0) {
                if (s.indexOf('=',eq+1)>=0 || !s.contains("x")) return "";
                Value diff=parse(s.substring(0,eq)).sub(parse(s.substring(eq+1)));
                if (diff.a.signum()==0) return "";
                return "x = "+format(diff.b.negate().divide(diff.a,MC));
            }
            Value result=parse(s);
            if (result.a.signum()!=0 || s.contains("x")) return "";
            return format(result.b);
        } catch (RuntimeException error) { return ""; }
    }
    private static String format(BigDecimal n) {
        if (n.precision()>1000 || Math.abs((long)n.scale())>1000) throw new ArithmeticException();
        return n.stripTrailingZeros().toPlainString();
    }
    private static Value parse(String s) {
        Parser p=new Parser(s); Value v=p.expression();
        if (p.i!=s.length()) throw new IllegalArgumentException();
        return v;
    }
    private static final class Value {
        final BigDecimal a,b;
        Value(BigDecimal a,BigDecimal b){this.a=a;this.b=b;}
        static Value num(BigDecimal b){return new Value(BigDecimal.ZERO,b);}
        Value add(Value v){return new Value(a.add(v.a,MC),b.add(v.b,MC));}
        Value sub(Value v){return new Value(a.subtract(v.a,MC),b.subtract(v.b,MC));}
        Value neg(){return new Value(a.negate(),b.negate());}
        Value mul(Value v){
            if(a.signum()!=0 && v.a.signum()!=0) throw new ArithmeticException();
            return new Value(a.multiply(v.b,MC).add(b.multiply(v.a,MC),MC),b.multiply(v.b,MC));
        }
        Value div(Value v){
            if(v.a.signum()!=0 || v.b.signum()==0) throw new ArithmeticException();
            return new Value(a.divide(v.b,MC), b.divide(v.b,MC));
        }
        Value pow(Value v){
            if(a.signum()!=0 || v.a.signum()!=0) throw new ArithmeticException();
            int n=v.b.intValueExact(); if(Math.abs((long)n)>100) throw new ArithmeticException();
            if(n==0 && b.signum()==0) throw new ArithmeticException();
            return num(n<0?BigDecimal.ONE.divide(b.pow(-n,MC),MC):b.pow(n,MC));
        }
    }
    private static final class Parser {
        final String s; int i;
        Parser(String s){this.s=s;}
        boolean take(char c){if(i<s.length()&&s.charAt(i)==c){i++;return true;}return false;}
        Value expression(){
            Value v=term();
            while(true){if(take('+'))v=v.add(term());else if(take('-'))v=v.sub(term());else return v;}
        }
        Value term(){
            Value v=unary();
            while(true){
                if(take('*'))v=v.mul(unary());
                else if(take('/'))v=v.div(unary());
                else if(i<s.length() && s.charAt(i)=='x')v=v.mul(unary());
                else return v;
            }
        }
        Value unary(){if(take('+'))return unary();if(take('-'))return unary().neg();return power();}
        Value power(){
            Value v=atom();
            if(take('^'))v=v.pow(unary());
            if(take('%'))v=v.div(Value.num(BigDecimal.valueOf(100)));
            return v;
        }
        Value atom(){
            if(take('(')){Value v=expression();if(!take(')'))throw new IllegalArgumentException();return v;}
            if(take('x'))return new Value(BigDecimal.ONE,BigDecimal.ZERO);
            // BigDecimal.sqrt is unavailable on older Android; use only exact integer roots here.
            if(take('√')){
                Value v=atom(); if(v.a.signum()!=0 || v.b.signum()<0) throw new IllegalArgumentException();
                long n=v.b.longValueExact(); if(n>1_000_000_000_000L)throw new IllegalArgumentException();
                long r=(long)Math.sqrt(n); if(r*r!=n)throw new IllegalArgumentException();
                return Value.num(BigDecimal.valueOf(r));
            }
            int start=i; boolean dot=false;
            while(i<s.length()){
                char c=s.charAt(i);
                if(c=='.'&&!dot){dot=true;i++;}
                else if(c>='0'&&c<='9')i++;else break;
            }
            if(start==i)throw new IllegalArgumentException();
            return Value.num(new BigDecimal(s.substring(start,i)));
        }
    }
}
