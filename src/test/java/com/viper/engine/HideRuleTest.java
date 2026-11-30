package com.viper.engine;
import org.junit.jupiter.api.Test;
import java.io.StringWriter;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class HideRuleTest {
    static AttackResult row(int status,int length,String type) {return new AttackResult(1,List.of("a,\"b"),status,length,1,false,List.of(),null,AttackResult.Outcome.COMPLETED,1,"","",null,type);}
    @Test void ruleIsExplicitAndInclusiveAndExportsPreserveHiddenRows() throws Exception {
        var rows=List.of(row(200,10,"Application/JSON; charset=utf-8"),row(200,11,"application/json"),row(404,10,"application/json"),row(200,10,"text/plain"));
        var rule=new HideRule(200,"application/json",10,11);
        assertEquals(2,rows.stream().filter(rule::matches).count());
        var visible=rows.stream().filter(r->!rule.matches(r)).toList();
        StringWriter all=new StringWriter(),filtered=new StringWriter();ResultCsv.write(all,rows);ResultCsv.write(filtered,visible);
        assertEquals(5,all.toString().lines().count());assertEquals(3,filtered.toString().lines().count());assertEquals(4,rows.size());
        assertTrue(all.toString().contains("a,\"\"b"));
        assertThrows(IllegalArgumentException.class,()->new HideRule(200,"",12,10));
    }
}
