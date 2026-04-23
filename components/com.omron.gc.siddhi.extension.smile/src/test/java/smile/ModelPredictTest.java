package smile;

import com.google.gson.Gson;
import io.siddhi.core.SiddhiAppRuntime;
import io.siddhi.core.SiddhiManager;
import io.siddhi.core.event.Event;
import io.siddhi.core.query.output.callback.QueryCallback;
import io.siddhi.core.stream.input.InputHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.Test;
import smile.feature.extraction.PCA;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test class for ModelPredictStreamProcessorExtension
 * Demonstrates how to invoke model methods (like PCA apply/transform) with input data
 */
public class ModelPredictTest {
    private static Logger logger = LoggerFactory.getLogger(ModelPredictTest.class);
    private Gson gson = new Gson();
    private AtomicInteger eventCount = new AtomicInteger(0);

    /**
     * Test PCA model transformation using modelPredict extension
     */
    @Test
    public void testIsolationForestModelTransform() throws InterruptedException {
        logger.info("Testing Isolation Forest model transformation with modelPredict");

        SiddhiManager siddhiManager = new SiddhiManager();

        // First, train an Isolation Forest model and store it
        // Then use modelPredict to transform new data
        String siddhiApp = "" +
                "define stream PredictStream (isolationForestModel string, testData string); \n" +

                "@info(name = 'predict-isolationForest') \n" +
                "from PredictStream#smile:modelPredict(isolationForestModel,'score', testData) \n" +
                "select predictedValue \n" +
                "insert into PredictionOutputStream;";
        
        SiddhiAppRuntime siddhiAppRuntime = siddhiManager.createSiddhiAppRuntime(siddhiApp);
        
        // Add callback to capture prediction output
        List<Event> predictionEvents = new ArrayList<>();
        siddhiAppRuntime.addCallback("predict-isolationForest", new QueryCallback() {
            @Override
            public void receive(long timestamp, Event[] inEvents, Event[] removeEvents) {
                if (inEvents != null) {
                    for (Event event : inEvents) {
                        predictionEvents.add(event);
                        logger.info("Prediction result: {}", event.getData(0));
                    }
                    eventCount.addAndGet(inEvents.length);
                }
            }
        });
        
        InputHandler predictHandler = siddhiAppRuntime.getInputHandler("PredictStream");
        siddhiAppRuntime.start();
        
        String modelPath = "E:\\git\\omron-siddhi-extension-smile\\components\\com.omron.gc.siddhi.extension.smile\\src\\test\\resources\\iforestTest.model";

        String testData = "[1,2]";
        predictHandler.send(new Object[]{modelPath, testData});
        Thread.sleep(1000);
        
        // Note: In a real scenario, you would need to pass the trained model from one stream to another
        // This is a simplified test showing the concept
        
        logger.info("Model predict test completed!");
        
        siddhiAppRuntime.shutdown();
        siddhiManager.shutdown();
    }
    
    /**
     * Test direct PCA model creation and method invocation
     */
    @Test
    public void testPCADirectMethodInvoke() {
        logger.info("Testing direct PCA method invocation");
        
        try {
            // Create training data
            double[][] trainData = new double[][] {
                {1.0, 2.0, 3.0},
                {4.0, 5.0, 6.0},
                {7.0, 8.0, 9.0},
                {10.0, 11.0, 12.0}
            };
            
            // Train PCA model
            PCA pcaModel = PCA.fit(trainData);
            logger.info("PCA model trained successfully");
            
            // Test data to transform
            double[] testData = new double[] {2.0, 3.0, 4.0};
            
            // Invoke apply method using reflection (simulating what the extension does)
            java.lang.reflect.Method applyMethod = PCA.class.getMethod("apply", double[].class);
            double[] transformed = (double[]) applyMethod.invoke(pcaModel, testData);
            
            logger.info("Original data: {}", gson.toJson(testData));
            logger.info("Transformed data: {}", gson.toJson(transformed));
            
            Assert.assertNotNull(transformed, "Transformed data should not be null");
            Assert.assertTrue(transformed.length > 0, "Transformed data should have values");
            
            logger.info("Direct method invocation test passed!");
            
        } catch (Exception e) {
            logger.error("Error invoking PCA method: {}", e.getMessage(), e);
            Assert.fail("Failed to invoke PCA method: " + e.getMessage());
        }
    }
    
    /**
     * Test method name flexibility
     */
    @Test
    public void testDifferentMethodNames() {
        logger.info("Testing different method names on PCA model");
        
        try {
            // Create training data
            double[][] trainData = new double[][] {
                {1.0, 2.0, 3.0},
                {4.0, 5.0, 6.0},
                {7.0, 8.0, 9.0}
            };
            
            // Train PCA model
            PCA pcaModel = PCA.fit(trainData);
            
            // Test different methods that might exist on PCA or similar models
            String[] possibleMethods = {"apply", "predict", "transform"};
            
            for (String methodName : possibleMethods) {
                try {
                    java.lang.reflect.Method method = PCA.class.getMethod(methodName, double[].class);
                    logger.info("Found method: {} with signature: {}", methodName, method);
                } catch (NoSuchMethodException e) {
                    logger.debug("Method {} not found on PCA class", methodName);
                }
            }
            
            logger.info("Method name flexibility test completed!");
            
        } catch (Exception e) {
            logger.error("Error testing method names: {}", e.getMessage(), e);
        }
    }
}
