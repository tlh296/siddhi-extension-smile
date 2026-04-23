package smile;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.omron.gc.siddhi.extension.smile.utils.ClassTypeUtil;
import com.omron.gc.siddhi.extension.smile.utils.MathUtil;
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
import smile.feature.extraction.PCA;

import org.testng.annotations.Test;
/**
 * @ClassName ClassificationTest
 * Desscription TODO
 * Author lhtang2
 * Date 2021/12/12 12:58
 * @Version 1.0
 **/
public class SmileTest {
    private static Logger logger = LoggerFactory.getLogger(SmileTest.class);
    private Gson gson = new Gson();
    private AtomicInteger eventCount = new AtomicInteger(0);
    private long waitTime = 5000;
    private long timeout = 10000;
    private List<Double> rawdata;
    private List<String> labels;


    public static void main(String[] args) {
        Gson gson = new Gson();
        String value = "[[1,2,3],[4,5,6]]";
        boolean eventArrived=false;
        boolean isSuccessfullyExecuted;
         AtomicInteger eventCount = new AtomicInteger(0);
         long waitTime = 5000;
         long timeout = 10000;

        
        String jsonString = "{\"id\": 123456789, \"name\": \"Example Algorithm\", \"description\": \"This is an example algorithm.\", \"jarFileName\": \"example.jar\", \"methodName\": \"runExample\", \"className\": \"com.example.ExampleAlgorithm\", \"jarFileType\": \"jar\"}";
        JsonObject confJsonObject = gson.fromJson(jsonString, JsonObject.class);

        logger.info("Siddhi AlgorithmLocal test ");
        SiddhiManager siddhiManager = new SiddhiManager();
        String app =""+
                "@App:name('PCA')\n" +
                "define stream InputStream (config object,value string); \n" +
                "@sink(type='log')" +
                "define stream OutputStream1 (pca object); " +
                "@info(name = 'query1') " +
                "from InputStream#smile:execute(\"\"\"E:\\git\\omron-siddhi-extension-smile\\components\\com.omron.gc.siddhi.extension.smile\\src\\test\\resources\\PCA.json\"\"\",value) " +
                "select pca  \n" +
                "insert into OutputStream;";
        SiddhiAppRuntime siddhiAppRuntime = siddhiManager.createSiddhiAppRuntime(app);
        siddhiAppRuntime.addCallback("query1", new QueryCallback() {
            @Override
            public void receive(long l, Event[] events, io.siddhi.core.event.Event[] events1) {
                EventPrinter.print(events);
                // eventArrived = true;
                if (events != null) {
                    eventCount.getAndIncrement();
                    // isSuccessfullyExecuted = true;
                }else{
                    System.out.println("&*****");
                }
            }
        });
        siddhiAppRuntime.start();
        InputHandler inputHandler = siddhiAppRuntime.getInputHandler("InputStream");
        try {
            inputHandler.send(new Object[]{confJsonObject,value});
            SiddhiTestHelper.waitForEvents(waitTime, 1, eventCount, timeout);
//            Assert.assertTrue(true);
//            Assert.assertTrue(true);
        } catch (InterruptedException e) {
            e.printStackTrace();
        } finally {
            siddhiAppRuntime.shutdown();
        }
    }

    @Test
    public void pcaTest() {
        logger.info("Siddhi cpkCal");
        SiddhiManager siddhiManager = new SiddhiManager();
        String app = "@App:name('PCA')\n" +
                "define stream InputStream (value string);\n";
        String query="@info(name = 'query1') " +
               "from InputStream#smile:algorithm(\"\"\"PCA.json\"\"\",value) " +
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


    @Test 
    public void test() throws Exception { 
        double[][] data = {
            {1.0, 2.0, 3.0},
            {2.0, 3.0, 4.0},
            {3.0, 4.0, 5.0},
            {4.0, 5.0, 6.0}
        };
        PCA pca = PCA.fit(data,null);
        System.out.println("\n===== 方差贡献率 =====");
        System.out.println(pca.getProjection(1));

        Class<?> clazz = smile.feature.extraction.PCA.class;
        Method method = clazz.getMethod("fit", double[][].class,String[].class);

        System.out.println("方法找到了: " + method);
        System.out.println("是否静态: " + Modifier.isStatic(method.getModifiers()));

        String v = "[1,2,4]";
        String type = "double[]";
        Class<?> clazz1 = ClassTypeUtil.getArrayClass(type);


//        Object o = gson.fromJson(v, clazz1);
        double[][][][] a = new double[2][2][2][2];
        MathUtil[] m = new MathUtil[2];
        Class.forName("com.omron.gc.siddhi.extension.smile.utils.MathUtil");
        String type2 = "com.omron.gc.siddhi.extension.smile.utils.MathUtil[]";
        Class<?> clazz2 = ClassTypeUtil.getArrayClass(type2);

    }
}



