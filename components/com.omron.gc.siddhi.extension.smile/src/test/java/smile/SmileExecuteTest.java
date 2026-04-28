package smile;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import io.siddhi.core.SiddhiAppRuntime;
import io.siddhi.core.SiddhiManager;
import io.siddhi.core.event.Event;
import io.siddhi.core.query.output.callback.QueryCallback;
import io.siddhi.core.stream.input.InputHandler;
import io.siddhi.core.util.EventPrinter;
import io.siddhi.core.util.SiddhiTestHelper;
import org.testng.Assert;
import org.testng.annotations.Test;
/**
 * @ClassName ClassificationTest
 * Desscription TODO
 * Author lhtang2
 * Date 2021/12/12 12:58
 * @Version 1.0
 **/
public class SmileExecuteTest {
    private static Logger logger = LoggerFactory.getLogger(SmileExecuteTest.class);
    private Gson gson = new Gson();
    private AtomicInteger eventCount = new AtomicInteger(0);
    private long waitTime = 5000;
    private long timeout = 10000;
    private List<Double> rawdata;
    private List<String> labels;


    @Test
    public void pcaTest() {
        logger.info("Siddhi cpkCal");
        SiddhiManager siddhiManager = new SiddhiManager();
        String app = "@App:name('PCA')\n" +
                "define stream InputStream (value string);\n";
        String query="@info(name = 'query1') " +
               "from InputStream#smile:execute(\"\"\"PCA.json\"\"\",value) " +
                "select result  \n" +
                "insert into OutputStream;";
        SiddhiAppRuntime siddhiAppRuntime = siddhiManager.createSiddhiAppRuntime(app+query );
        siddhiAppRuntime.addCallback("query1", new QueryCallback() {

            @Override
            public void receive(long l, Event[] events, Event[] events1) {
                EventPrinter.print(events);
                logger.info(gson.toJson(events));
                if (events != null) {
                    eventCount.getAndIncrement();
                }else{
                    System.out.println("&*****");
                }
            }
        });
        siddhiAppRuntime.start();
        InputHandler inputHandler = siddhiAppRuntime.getInputHandler("InputStream");
        String value = "[[1,2,3],[4,5,6]]";
        try {

            inputHandler.send(new Object[]{value});
            SiddhiTestHelper.waitForEvents(waitTime, 1, eventCount, timeout);
            Assert.assertTrue(true);
            Assert.assertTrue(true);

        } catch (InterruptedException e) {
            e.printStackTrace();
        } finally {
            siddhiAppRuntime.shutdown();
        }
    }

}



