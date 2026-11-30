package com.viper.engine;
import java.io.*;
import java.util.List;
public final class ResultCsv {
    private ResultCsv() {}
    public static void write(Writer writer, List<AttackResult> rows) throws IOException {
        writer.write("Index,Payloads,Status,Body length,Time ms,Outcome,Attempts,Error,Content type,Grep matches\n");
        for(var r:rows) {
            Object[] values={r.index(),r.payloadLabel(),r.statusCode(),r.responseLength(),r.timeMillis(),r.outcome(),r.attempts(),r.errorMessage(),r.contentType(),r.grepMatches()};
            for(int i=0;i<values.length;i++) { if(i>0)writer.write(','); writer.write(cell(String.valueOf(values[i]))); }
            writer.write('\n');
        }
    }
    static String cell(String s) { return "\""+s.replace("\"","\"\"")+"\""; }
}
