package com.tridev.studysaathi;
import java.io.IOException;
import java.util.Locale;

/** Fixed public messages only. No raw upstream exception or response is displayed. */
final class PrivateReleaseDiagnostics {
    private PrivateReleaseDiagnostics(){}
    static final class Failure extends IOException {
        final String code;
        Failure(String code){super("Private transport failed");this.code=code;}
    }
    static boolean noStore(String value){
        if(value==null)return false;
        for(String part:value.split(","))if("no-store".equals(part.trim().toLowerCase(Locale.ROOT)))return true;
        return false;
    }
    static String responseCode(int status,String code){
        if(code==null)code="";
        for(String role:new String[]{"SHARED","FAMILY"}){
            if(status==401)for(String suffix:new String[]{"TOKEN_INVALID","LOOKUP_REJECTED","ACCOUNT_REJECTED","SESSION_METADATA","SESSION_REVOKED","IDENTITY_REJECTED"})
                if(code.equals(role+"_"+suffix))return code;
            if(status==403&&code.equals(role+"_NOT_AUTHORIZED"))return code;
            if(status==503)for(String suffix:new String[]{"API_KEY","CONNECTION","UNAVAILABLE","RESPONSE","JWKS_CONNECTION","JWKS_UNAVAILABLE","JWKS_RESPONSE"})
                if(code.equals(role+"_"+suffix))return code;
        }
        switch(status){
            case 400: case 404: case 413:return "INVALID_REQUEST";
            case 401:return "AUTH_REJECTED";
            case 403:return "NOT_AUTHORIZED";
            case 409:return "REQUEST_ACTIVE".equals(code)?"REQUEST_ACTIVE":"REQUEST_UNAVAILABLE";
            case 429:return "RATE_LIMIT";
            case 503:return "DISABLED".equals(code)?"DISABLED":"REQUEST_SERVICE_UNAVAILABLE".equals(code)?"REQUEST_SERVICE_UNAVAILABLE":"SERVICE_UNAVAILABLE";
            default:return "HTTP_FAILURE";
        }
    }
    static String message(Exception e){
        String code=e instanceof Failure?((Failure)e).code:"RESPONSE_INVALID";
        // Only callers can construct Failure, using fixed literals or responseCode().
        String advice;
        if(code.endsWith("_API_KEY"))advice="Check the corresponding project API key restrictions.";
        else if(code.endsWith("_SESSION_REVOKED")||code.equals("LOCAL_AUTH"))advice="Check the verified integration session; sign in again only if needed.";
        else if(code.endsWith("_SESSION_METADATA"))advice="Account session metadata could not be verified.";
        else if(code.endsWith("_NOT_AUTHORIZED")||code.endsWith("_IDENTITY_REJECTED")||code.equals("NOT_AUTHORIZED"))advice="Check the authorized Google account and pilot binding.";
        else if(code.endsWith("_TOKEN_INVALID")||code.endsWith("_LOOKUP_REJECTED")||code.endsWith("_ACCOUNT_REJECTED")||code.equals("AUTH_REJECTED"))advice="Check Firebase authentication for the indicated account.";
        else if(code.equals("REQUEST_ACTIVE"))advice="Cancel the existing request or wait until it expires.";
        else if(code.equals("REQUEST_UNAVAILABLE")||code.equals("EXPIRED"))advice="Create a fresh two-minute request.";
        else if(code.equals("DISABLED"))advice="Private test service is disabled.";
        else if(code.equals("RATE_LIMIT"))advice="Wait before trying again.";
        else if(code.equals("INVALID_REQUEST"))advice="Check the verification code.";
        else if(code.equals("TLS_FAILURE"))advice="Secure connection could not be verified.";
        else advice="Check the private test service and retry.";
        return "Verification unsuccessful ["+code+"]. "+advice+" No access granted.";
    }
}
