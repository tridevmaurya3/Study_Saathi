package com.tridev.studysaathi.registry;
import java.util.*;
import com.tridev.studysaathi.registry.StudentMappingPlanner.*;

/** Isolated fixture only, independent of actual Room student entities and backup. */
public final class StudentMappingFixture {
    private static final String FAMILY="demo-education-family";
    private final Map<String,Long> bindings=new LinkedHashMap<>();
    public static final List<String> CHILDREN=Collections.unmodifiableList(Arrays.asList("child-A","child-B"));
    private static boolean child(String s){return "child-A".equals(s)||"child-B".equals(s);}
    private static LocalStudent student(long id){return new LocalStudent(id,1000+id);}
    private static boolean valid(long id,String child){return id==1||id==2||id==("child-A".equals(child)?101:102);}
    public Long mapped(String child){return bindings.get(child);}
    public static String label(long id){return id==1?"Demo Student A · Class 6":id==2?"Demo Student B · Class 7":id==101?"New fixture student A · Grade not set":id==102?"New fixture student B · Grade not set":"Unknown";}
    public long newId(String child){if(!child(child))throw new IllegalArgumentException("Invalid child");return "child-A".equals(child)?101:102;}
    public Result review(String child,long id,boolean confirmed){
        if(!child(child)||!valid(id,child))return Result.STALE_OR_FOREIGN;
        List<Binding> rows=new ArrayList<>();
        for(Map.Entry<String,Long> e:bindings.entrySet())rows.add(new Binding(new RegistryIdentity(FAMILY,e.getKey()),student(e.getValue())));
        return StudentMappingPlanner.plan(FAMILY,new RegistryIdentity(FAMILY,child),student(id),Arrays.asList(student(1),student(2),student(101),student(102)),rows,confirmed);
    }
    public void save(String child,long id,boolean confirmed){
        Result r=review(child,id,confirmed);
        if(!confirmed||(r!=Result.READY&&r!=Result.ALREADY_MAPPED))throw new IllegalArgumentException("Mapping denied");
        bindings.put(child,id);
    }
    public void unlink(String child){if(!child(child))throw new IllegalArgumentException("Invalid child");bindings.remove(child);}
    public String encode(){StringBuilder b=new StringBuilder("mapping-fixture-v1\n");for(String c:CHILDREN)if(bindings.containsKey(c))b.append(c).append(',').append(bindings.get(c)).append('\n');return b.toString();}
    public static StudentMappingFixture decode(String text){
        if(text==null||text.length()>256||!text.startsWith("mapping-fixture-v1\n")||!text.endsWith("\n"))throw new IllegalArgumentException("Invalid fixture");
        StudentMappingFixture f=new StudentMappingFixture();
        for(String line:text.substring("mapping-fixture-v1\n".length()).split("\n",-1)){
            if(line.isEmpty())continue;
            String[] row=line.split(",",-1);
            if(row.length!=2||f.mapped(row[0])!=null)throw new IllegalArgumentException("Invalid fixture");
            f.save(row[0],Long.parseLong(row[1]),true);
        }
        return f;
    }
}
