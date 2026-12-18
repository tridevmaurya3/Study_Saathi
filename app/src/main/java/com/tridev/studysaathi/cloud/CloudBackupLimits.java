package com.tridev.studysaathi.cloud;

/** Shared wire and restore bounds. One fully published generation remains authoritative. */
public final class CloudBackupLimits {
    public static final int MAX_RAW_BYTES = 96 * 1024 * 1024;
    public static final int MAX_CHUNKS = 320;
    public static final int CHUNK_CHARACTERS = 450_000;
    public static final int CHUNKS_PER_BATCH = 12;
    public static final long MAX_DIGITAL_IMAGE_BYTES = 32L * 1024 * 1024;
    public static final String GENERATION_STORAGE = "generation_v2";
    private CloudBackupLimits(){}
    public static int endOfBatch(int offset,int count){
        if(offset<0||count<0||offset>count)throw new IllegalArgumentException("Invalid chunk count");
        return Math.min(count,offset+CHUNKS_PER_BATCH);
    }
    public static boolean safeGenerationId(String id){return id!=null&&id.matches("[A-Za-z0-9_-]{1,100}");}
    public static boolean validCount(int count){return count>0&&count<=MAX_CHUNKS;}
    public static boolean usesGeneration(String storage){
        if(storage==null||storage.isEmpty())return false;
        if(GENERATION_STORAGE.equals(storage))return true;
        throw new IllegalArgumentException("Unsupported cloud chunk storage.");
    }
}
