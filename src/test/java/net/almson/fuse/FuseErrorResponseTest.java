/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/UnitTests/JUnit5TestClass.java to edit this template
 */
package net.almson.fuse;

import jnr.constants.platform.Errno;
import static net.almson.util.LoopUtils.range;
import net.almson.util.Time;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Timeout;

/**
 *
 * @author alex
 */
public class FuseErrorResponseTest {
    
    @Disabled
    @Test
    @Timeout(2)
    void timeThrowException() {
        int counter = 0;
        Time start = Time.now();
        for (int i : range(100_000))
            try {
                throw new Exception("" + counter);
            }
            catch (Exception e) {
                counter++;
            }
        Time total = Time.now().minus(start);
        System.out.println("Total time: " + total);
        System.out.println( "Time per iteration: " + total.toNanos()/counter + "ns");
    }
    
    @Disabled
    @Test
    @Timeout(2)
    void timeThrowFuseErrorResponse() {
        int counter = 0;
        Time start = Time.now();
        for (int i : range(100_000_000))
            try {
                throw new FuseErrorResponse(Errno.valueOf((i % 10) + 1));
            }
            catch (FuseErrorResponse e) {
                counter++;
            }
        Time total = Time.now().minus(start);
        System.out.println("Total time: " + total);
        System.out.println( "Time per iteration: " + total.toNanos()/counter + "ns");
    }
    
}
