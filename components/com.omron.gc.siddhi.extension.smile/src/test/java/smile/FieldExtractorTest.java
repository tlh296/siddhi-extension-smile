package smile;

import com.google.gson.Gson;
import io.siddhi.core.SiddhiAppRuntime;
import io.siddhi.core.SiddhiManager;
import io.siddhi.core.event.Event;
import io.siddhi.core.query.output.callback.QueryCallback;
import io.siddhi.core.stream.input.InputHandler;
import io.siddhi.core.util.EventPrinter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.Test;
import smile.feature.extraction.PCA;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test class for FieldExtractorStreamProcessorExtension
 * Demonstrates how to extract fields from PCA results
 */
public class FieldExtractorTest {
    private static Logger logger = LoggerFactory.getLogger(FieldExtractorTest.class);
    private Gson gson = new Gson();
    private AtomicInteger eventCount = new AtomicInteger(0);

    /**
     * Test extracting fields from PCA result object
     */
    @Test
    public void testExtractPCAFields() throws InterruptedException {
        logger.info("Testing field extraction from PCA result");
        
        SiddhiManager siddhiManager = new SiddhiManager();
        
        // Define Siddhi application with field extractor
        String siddhiApp = "" +
                "define stream InputStream (data string); \n" +
                "@info(name = 'pca-query') \n" +
                "from InputStream#smile:execute(\"\"\"E:\\git\\omron-siddhi-extension-smile\\components\\com.omron.gc.siddhi.extension.smile\\src\\test\\resources\\PCA.json\"\"\", data) \n" +
                "#smile:fieldExtractor(pca, 'mu', 'proportion', 'eigvectors') \n" +
                "select mu, proportion, eigvectors \n" +
                "insert into OutputStream;";
        
        SiddhiAppRuntime siddhiAppRuntime = siddhiManager.createSiddhiAppRuntime(siddhiApp);
        
        // Add callback to capture output
        List<Event> receivedEvents = new ArrayList<>();
        siddhiAppRuntime.addCallback("pca-query", new QueryCallback() {
            @Override
            public void receive(long timestamp, Event[] inEvents, Event[] removeEvents) {
                if (inEvents != null) {
                    for (Event event : inEvents) {
                        receivedEvents.add(event);
                        logger.info("Received event: {}", event);
                        logger.info("Variance: {}", event.getData(0));
                        logger.info("Center: {}", event.getData(1));
                        logger.info("Loadings: {}", event.getData(2));
                    }
                    eventCount.addAndGet(inEvents.length);
                }
            }
        });

        // Get input handler and send test data
        InputHandler inputHandler = siddhiAppRuntime.getInputHandler("InputStream");
        siddhiAppRuntime.start();
        
        // Create test data (3 samples with 3 features each)
         String testData = "[[1,2,3],[4,5,6]]";
        
         inputHandler.send(new Object[]{testData});

        // Wait for processing
        Thread.sleep(2000);
        
        // Verify results
        Assert.assertTrue(eventCount.get() > 0, "Should receive at least one event");
        Assert.assertFalse(receivedEvents.isEmpty(), "Should have received events");
        
        // Validate extracted fields
        Event firstEvent = receivedEvents.get(0);
        Assert.assertNotNull(firstEvent.getData(0), "Variance should not be null");
        Assert.assertNotNull(firstEvent.getData(1), "Center should not be null");
        Assert.assertNotNull(firstEvent.getData(2), "Loadings should not be null");
        
        logger.info("Total events received: {}", eventCount.get());
        logger.info("Field extraction test passed!");
        
        siddhiAppRuntime.shutdown();
        siddhiManager.shutdown();
    }
    
}
