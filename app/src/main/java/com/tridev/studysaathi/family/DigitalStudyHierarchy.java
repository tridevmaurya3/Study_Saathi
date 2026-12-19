package com.tridev.studysaathi.family;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** The existing digital export contract's parent relationships. No permissions granted here. */
final class DigitalStudyHierarchy {
    private static final Map<String,String> PARENTS;
    static {
        Map<String,String> m=new LinkedHashMap<>();
        m.put("school_subjects","school_curriculum_profiles");
        m.put("school_books","school_subjects");
        m.put("school_book_chapters","school_books");
        m.put("school_book_chapter_contents","school_book_chapters");
        m.put("school_book_chapter_pages","school_book_chapters");
        PARENTS=Collections.unmodifiableMap(m);
    }
    private DigitalStudyHierarchy(){}
    static String parentTable(String table) {
        String parent=PARENTS.get(table);
        return parent==null?"":parent;
    }
    // SQL expression only over hard-coded contract table names and the fixed queue alias.
    static String parentTableSql() {
        StringBuilder sql=new StringBuilder("CASE q.table_name");
        for(Map.Entry<String,String> e:PARENTS.entrySet())
            sql.append(" WHEN '").append(e.getKey()).append("' THEN '").append(e.getValue()).append("'");
        return sql.append(" ELSE '' END").toString();
    }
}
