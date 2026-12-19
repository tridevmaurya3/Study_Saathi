package com.tridev.studysaathi.data.ai;

import java.util.Locale;
import java.util.regex.Pattern;

/** Conservative local checks for known school-science contradictions; not a general fact checker. */
public final class FactualAccuracyGuard {
    private FactualAccuracyGuard() {}
    public static final String INSTRUCTION = "Cross-check factual claims, calculations, definitions and examples against the approved evidence. "
            + "Do not repeat contradictory or ambiguous OCR as fact. In food-chain classifications, elephants, cows and deer are herbivores; "
            + "lions, tigers and domestic cats are carnivores; humans are omnivores. Green photosynthetic plants are autotrophs; animals are heterotrophs. "
            + "If the supplied source conflicts with established facts, state the uncertainty rather than invent a citation.";
    private static final Pattern ELEPHANT = terms("elephants?|हाथी|हाथियों");
    private static final Pattern PLANT_EATERS = terms("elephants?|cows?|deer|हाथी|हाथियों|गाय|गायें|हिर[णन]");
    private static final Pattern MEAT_EATERS = terms("lions?|tigers?|domestic cats?|cats?|शेर|बाघ|बिल्ल[ीि]यों|बिल्ली|बिल्लियाँ");
    private static final Pattern HERBIVORE = terms("herbivores?|herbivorous|शाकाहारी|शाकाहार[ीि]यों|हर्बिवोर[स]?|हर्बीवोर[स]?");
    private static final Pattern CARNIVORE = terms("carnivores?|carnivorous|मांसाहारी|मांसाहारियों|कार्निवोर[स]?|कार्नीवोर[स]?|कार्निवोरस");
    private static final Pattern OMNIVORE = terms("omnivores?|omnivorous|सर्वाहारी|सर्वाहारियों|ऑम्निवोर[स]?|ऑम्नीवोर[स]?|ओम्निवोर[स]?");
    private static final Pattern ONLY_MEAT = Pattern.compile("(?iu)only (?:eat|eats) meat|(?:eat|eats) only meat|केवल मांस खाते|सिर्फ मांस खाते");
    private static final Pattern NEGATION = terms("not|never|incorrect|false|wrong|नहीं|गलत|असत्य");
    private static Pattern terms(String alternatives) {
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])(?:"+ alternatives +")(?![\\p{L}\\p{M}])");
    }
    public static boolean conflicts(String text) {
        if (text == null) return false;
        for (String part : text.split("(?<=[.!?।;\\n])")) {
            // Questions, corrections and contrasts are not asserted classifications.
            if (part.trim().isEmpty() || part.trim().endsWith("?") || NEGATION.matcher(part).find()) continue;
            if (part.matches("(?iu)^\\s*(?:question|प्रश्न|सवाल|which|what|is |are |क्या|कौन).*")) continue;
            for (String clause : part.split("(?iu)\\b(?:whereas|while|but)\\b|जबकि|लेकिन")) {
                boolean herb = HERBIVORE.matcher(clause).find();
                boolean carn = CARNIVORE.matcher(clause).find();
                boolean omni = OMNIVORE.matcher(clause).find();
                int categories = (herb?1:0)+(carn?1:0)+(omni?1:0);
                // Several category labels in a clause may be a valid comparison.
                if (categories > 1) continue;
                if ((carn || omni || ONLY_MEAT.matcher(clause).find()) && PLANT_EATERS.matcher(clause).find()) return true;
                if ((herb || omni) && MEAT_EATERS.matcher(clause).find()) return true;
            }
        }
        return false;
    }
    public static boolean invalidExamAnswer(String question,String correct,String explanation,String type) {
        if (conflicts(explanation) || conflicts(correct)) return true;
        if ("truefalse".equals(type)) return "true".equalsIgnoreCase(correct) && conflicts(question.replaceFirst("\\?\\s*$",""));
        // MCQ questions can intentionally contain incorrect distractors. Only inspect the selected key.
        String q=question.toLowerCase(Locale.ROOT);
        if (NEGATION.matcher(q).find()) return false;
        if (ELEPHANT.matcher(correct).find() && (CARNIVORE.matcher(q).find() || OMNIVORE.matcher(q).find())
                && !HERBIVORE.matcher(q).find()) return true;
        if (ELEPHANT.matcher(q).find() && (CARNIVORE.matcher(correct).find() || OMNIVORE.matcher(correct).find())
                && !HERBIVORE.matcher(correct).find()) return true;
        return false;
    }
    /** Preserves saved source data and blocks a known contradictory generated lesson section at display time. */
    public static String safeLessonSection(String text, boolean hindi) {
        if (!conflicts(text)) return text;
        StringBuilder out=new StringBuilder();
        boolean corrected=false;
        for(String sentence:text.split("(?<=[.!?।;\\n])")){
            if(conflicts(sentence)){
                if(!corrected){
                    out.append(hindi
                        ? "हाथी, गाय और हिरण शाकाहारी हैं। शेर, बाघ और बिल्ली मांसाहारी हैं। मनुष्य सर्वाहारी है। "
                        : "Elephants, cows and deer are herbivores. Lions, tigers and cats are carnivores. Humans are omnivores. ");
                    corrected=true;
                }
            }else out.append(sentence);
        }
        return out.toString().trim();
    }
}
