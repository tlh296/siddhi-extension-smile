package com.omron.gc.siddhi.extension.smile;

import io.siddhi.annotation.Example;
import io.siddhi.annotation.Extension;
import io.siddhi.annotation.Parameter;
import io.siddhi.annotation.ParameterOverload;
import io.siddhi.annotation.ReturnAttribute;
import io.siddhi.annotation.util.DataType;
import io.siddhi.core.config.SiddhiQueryContext;
import io.siddhi.core.event.ComplexEventChunk;
import io.siddhi.core.event.stream.MetaStreamEvent;
import io.siddhi.core.event.stream.StreamEvent;
import io.siddhi.core.event.stream.StreamEventCloner;
import io.siddhi.core.event.stream.holder.StreamEventClonerHolder;
import io.siddhi.core.event.stream.populater.ComplexEventPopulater;
import io.siddhi.core.executor.ExpressionExecutor;
import io.siddhi.core.query.processor.ProcessingMode;
import io.siddhi.core.query.processor.Processor;
import io.siddhi.core.query.processor.stream.StreamProcessor;
import io.siddhi.core.util.config.ConfigReader;
import io.siddhi.core.util.snapshot.state.State;
import io.siddhi.core.util.snapshot.state.StateFactory;
import io.siddhi.query.api.definition.AbstractDefinition;
import io.siddhi.query.api.definition.Attribute;
import io.siddhi.query.api.exception.SiddhiAppValidationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.omron.gc.siddhi.extension.smile.utils.ArrayTypeParserUtil;
import com.omron.gc.siddhi.extension.smile.utils.ConfigLoaderUtil;
import com.omron.gc.siddhi.extension.smile.utils.MethodMatcherUtil;

/**
 * Invokes prediction/transformation methods on model objects.
 * This extension allows you to call methods like predict(), apply(), transform() 
 * on trained model objects (like PCA, classifiers, etc.) with input data.
 * 
 * Supports two modes:
 * 1. Direct model object: Pass the trained model object directly
 * 2. Model file path: Pass a string path to a serialized model file (.bin, .model, etc.)
 * 
 * Input data can be:
 * - Single values (double, int, String)
 * - Arrays as strings: "[1.0, 2.0, 3.0]" will be parsed to double[]
 * - Multi-dimensional arrays as strings: "[[1.0, 2.0], [3.0, 4.0]]" will be parsed to double[][]
 * - Multiple parameters for methods requiring multiple arguments
 */
@Extension(
        name = "modelPredict",
        namespace = "smile",
        description = "Invokes prediction or transformation methods on model objects. " +
                "Supports calling methods like predict(), apply(), transform() on trained models " +
                "with input data and returns the prediction result. " +
                "Accepts either a model object directly or a file path to a serialized model. " +
                "Input data can be passed as strings for arrays (e.g., '[1.0, 2.0, 3.0]' for double[]).",
        parameters = {
                @Parameter(name = "model.object.or.path",
                        description = "The trained model object OR a file path (String) to a serialized model file. " +
                                "If String is provided, it will be treated as a file path and the model will be loaded.",
                        type = {DataType.OBJECT, DataType.STRING},
                        dynamic = true,
                        optional = false),
                @Parameter(name = "method.name",
                        description = "The method name to invoke on the model (e.g., 'predict', 'apply', 'transform').",
                        type = {DataType.STRING},
                        dynamic = false,
                        optional = false),
                @Parameter(name = "input.data",
                        description = "One or more input data parameters to be passed to the model method. " +
                                "Can be single values, custom objects, or arrays as strings " +
                                "(e.g., '[1.0, 2.0, 3.0]' for double[], '[[1.0, 2.0], [3.0, 4.0]]' for double[][]). " +
                                "The number of parameters depends on the method signature.",
                        type = {DataType.OBJECT, DataType.STRING, DataType.INT, DataType.LONG, DataType.FLOAT, DataType.DOUBLE, DataType.BOOL},
                        dynamic = true,
                        optional = true,
                        defaultValue = "null")
        },
        parameterOverloads = {
                @ParameterOverload(parameterNames = {"model.object.or.path", "method.name"}),
                @ParameterOverload(parameterNames = {"model.object.or.path", "method.name", "input.data"}),
                @ParameterOverload(parameterNames = {"model.object.or.path", "method.name", "input.data", "..."})
        },
        returnAttributes = {
                @ReturnAttribute(
                        name = "predictedValue",
                        description = "The result of invoking the model method (prediction or transformation result).",
                        type = {DataType.OBJECT}
                )
        },
        examples = {

                @Example(
                        syntax = "define stream InputStream (modelPath string, dataStr string);\n" +
                                "@info(name = 'pca-from-string')\n" +
                                "from InputStream#smile:modelPredict('/path/to/pca.model', 'apply', '[1.0, 2.0, 3.0]')\n" +
                                "select predictedValue\n" +
                                "insert into OutputStream;",
                        description = "Loads PCA model from file and applies transformation. Input array is passed as string."
                ),
                @Example(
                        syntax = "define stream InputStream (modelPath string, dataStr string);\n" +
                                "@info(name = 'multi-dim-array')\n" +
                                "from InputStream#smile:modelPredict('/path/to/model.bin', 'transform', '[[1.0, 2.0], [3.0, 4.0]]')\n" +
                                "select predictedValue\n" +
                                "insert into OutputStream;",
                        description = "Passes multi-dimensional array as string for methods requiring double[][]."
                ),
                @Example(
                        syntax = "define stream InputStream (classifier object, features string);\n" +
                                "@info(name = 'classification')\n" +
                                "from InputStream#smile:modelPredict(classifier, 'predict', features)\n" +
                                "select predictedValue as predictedClass\n" +
                                "insert into OutputStream;",
                        description = "Uses a trained classifier to predict the class of new data."
                ),
                @Example(
                        syntax = "define stream InputStream (model object, param1 double, param2 int, param3 string);\n" +
                                "@info(name = 'multi-params')\n" +
                                "from InputStream#smile:modelPredict(model, 'customMethod', param1, param2, param3)\n" +
                                "select predictedValue as result\n" +
                                "insert into OutputStream;",
                        description = "Calls a method with multiple parameters of different types."
                ),
                @Example(
                        syntax = "define stream InputStream (model object);\n" +
                                "@info(name = 'no-params')\n" +
                                "from InputStream#smile:modelPredict(model, 'getStatus')\n" +
                                "select predictedValue as status\n" +
                                "insert into OutputStream;",
                        description = "Calls a method without any input parameters."
                )
        }
)
public class ModelPredictStreamProcessorExtension extends StreamProcessor<ModelPredictStreamProcessorExtension.ExtensionState> {

    private static final Logger logger = LoggerFactory.getLogger(ModelPredictStreamProcessorExtension.class);

    private List<Attribute> returnAttributes;
    private String methodName;

    @Override
    public void start() {
        // No initialization required
    }

    @Override
    public void stop() {
        // Optional: Clear model cache when stopping
        // modelCache.clear();
    }

    @Override
    protected void process(ComplexEventChunk<StreamEvent> complexEventChunk, Processor processor,
                          StreamEventCloner streamEventCloner, ComplexEventPopulater complexEventPopulater,
                          ExtensionState extensionState) {

        synchronized (this) {
            ComplexEventChunk<StreamEvent> outputStreamEventChunk = new ComplexEventChunk<>();
            
            while (complexEventChunk.hasNext()) {
                StreamEvent streamEvent = complexEventChunk.next();

                try {
                    // Get the model object or path
                    Object modelOrPath = extensionState.modelExecutor.execute(streamEvent);
                    
                    if (modelOrPath == null) {
                        logger.warn("Model object/path is null, skipping prediction");
                        complexEventChunk.remove();
                        continue;
                    }

                    // Load model if it's a file path using utility
                    Object modelObject = ConfigLoaderUtil.loadModelIfNeeded(modelOrPath);
                    
                    if (modelObject == null) {
                        logger.error("Failed to load model from: {}", modelOrPath);
                        complexEventChunk.remove();
                        continue;
                    }

                    // Get the raw input data first (without type conversion)
                    Object[] rawDataArray = new Object[extensionState.dataExecutors.size()];
                    for (int i = 0; i < extensionState.dataExecutors.size(); i++) {
                        rawDataArray[i] = extensionState.dataExecutors.get(i).execute(streamEvent);
                    }
                    
                    // Invoke the method on the model with smart type conversion
                    Object result = invokeModelMethod(modelObject, rawDataArray, methodName);

                    // Create output event with prediction result
                    StreamEvent outputStreamEvent = streamEventCloner.copyStreamEvent(streamEvent);
                    complexEventPopulater.populateComplexEvent(outputStreamEvent, new Object[]{result});

                    // Send to next processor
                    complexEventChunk.remove();
                    outputStreamEventChunk.add(outputStreamEvent);

                } catch (Exception e) {
                    logger.error("Error invoking model method: {}", e.getMessage(), e);
                    throw new RuntimeException("Failed to invoke model method: " + e.getMessage(), e);
                }
            }

            // Pass the processed events to the next processor
            if (outputStreamEventChunk.getFirst() != null) {
                nextProcessor.process(outputStreamEventChunk);
            }
        }
    }

    /**
     * Invokes the specified method on the model object with the given input data.
     */
    private Object invokeModelMethod(Object model, Object[] inputDataArray, String methodName) throws Exception {
        Class<?> modelClass = model.getClass();
        
        // Find appropriate method based on actual input data types and dimensions
        Method method = findAppropriateMethod(modelClass, methodName, inputDataArray);
        
        if (method == null) {
            StringBuilder paramTypes = new StringBuilder();
            for (int i = 0; i < inputDataArray.length; i++) {
                if (i > 0) paramTypes.append(", ");
                paramTypes.append(inputDataArray[i] == null ? "null" : inputDataArray[i].getClass().getSimpleName());
            }
            throw new NoSuchMethodException(
                    "Method '" + methodName + "' not found in class " + modelClass.getName() + 
                    " with " + inputDataArray.length + " parameters: [" + paramTypes.toString() + "]");
        }

        // Convert input data to match method parameter types and invoke
        Object result = convertAndInvoke(model, inputDataArray, method);
        
        return result;
    }

    /**
     * Converts input data to match the method's parameter types and invokes the method.
     */
    private Object convertAndInvoke(Object model, Object[] inputData, Method method) throws Exception {
        Class<?>[] paramTypes = method.getParameterTypes();
        Object[] convertedArgs = new Object[inputData.length];
        
        for (int i = 0; i < inputData.length; i++) {
            Class<?> targetType = (i < paramTypes.length) ? paramTypes[i] : Object.class;
            convertedArgs[i] = ArrayTypeParserUtil.parseAndConvertValue(inputData[i], targetType);
        }
        
        logger.debug("Invoking method {} on model of type {} with {} parameters", 
                     method.getName(), model.getClass().getName(), convertedArgs.length);
        return method.invoke(model, convertedArgs);
    }

    /**
     * Finds the appropriate method to invoke based on the method name and input data types.
     */
    private Method findAppropriateMethod(Class<?> clazz, String methodName, Object[] inputDataArray) {
        int paramCount = inputDataArray.length;
        
        // Infer actual parameter types from input data
        Class<?>[] actualParamTypes = MethodMatcherUtil.inferParameterTypes(inputDataArray);
        
        // Use utility method to find best matching method
        return MethodMatcherUtil.findBestMatchingMethod(clazz, methodName, paramCount, actualParamTypes);
    }

    @Override
    protected StateFactory<ExtensionState> init(MetaStreamEvent metaStreamEvent,
                                                AbstractDefinition abstractDefinition,
                                                ExpressionExecutor[] attributeExpressionExecutors,
                                                ConfigReader configReader,
                                                StreamEventClonerHolder streamEventClonerHolder,
                                                boolean outputExpectsExpiredEvents,
                                                boolean findToBeExecuted,
                                                SiddhiQueryContext siddhiQueryContext) {

        if (attributeExpressionExecutors.length < 2) {
            throw new SiddhiAppValidationException(
                    "modelPredict requires at least 2 parameters: model object/path and method name");
        }

        // First parameter is the model object or path executor
        ExpressionExecutor modelExecutor = attributeExpressionExecutors[0];
        
        // Second parameter is the method name (must be a constant string)
        ExpressionExecutor methodNameExecutor = attributeExpressionExecutors[1];
        
        // Validate that method name is a constant
        if (!(methodNameExecutor instanceof io.siddhi.core.executor.ConstantExpressionExecutor)) {
            throw new SiddhiAppValidationException(
                    "modelPredict's method.name (2nd) parameter must be a constant string, but found a dynamic parameter");
        }
        
        this.methodName = (String) ((io.siddhi.core.executor.ConstantExpressionExecutor) methodNameExecutor).getValue();
        
        if (this.methodName == null || this.methodName.trim().isEmpty()) {
            throw new SiddhiAppValidationException("Method name cannot be null or empty");
        }
        
        logger.info("Initialized modelPredict with method: {}", this.methodName);
        
        // Remaining parameters (from index 2 onwards) are input data executors
        List<ExpressionExecutor> dataExecutors = new ArrayList<>();
        for (int i = 2; i < attributeExpressionExecutors.length; i++) {
            dataExecutors.add(attributeExpressionExecutors[i]);
        }
        
        logger.info("Number of input data parameters: {}", dataExecutors.size());

        // Create return attribute for prediction result
        this.returnAttributes = new ArrayList<>();
        this.returnAttributes.add(new Attribute("predictedValue", Attribute.Type.OBJECT));

        final List<ExpressionExecutor> finalDataExecutors = dataExecutors;
        return () -> new ExtensionState(modelExecutor, finalDataExecutors);
    }

    @Override
    public List<Attribute> getReturnAttributes() {
        return returnAttributes;
    }

    @Override
    public ProcessingMode getProcessingMode() {
        return ProcessingMode.BATCH;
    }

    /**
     * Clears the model cache. Useful for testing or memory management.
     */
    public static void clearModelCache() {
        ConfigLoaderUtil.clearModelCache();
    }

    /**
     * Returns the number of cached models.
     */
    public static int getCachedModelCount() {
        return ConfigLoaderUtil.getCachedModelCount();
    }

    static class ExtensionState extends State {
        private final ExpressionExecutor modelExecutor;
        private final List<ExpressionExecutor> dataExecutors;
        private final Map<String, Object> state;

        private ExtensionState(ExpressionExecutor modelExecutor, List<ExpressionExecutor> dataExecutors) {
            this.modelExecutor = modelExecutor;
            this.dataExecutors = dataExecutors;
            this.state = new HashMap<>();
        }

        @Override
        public boolean canDestroy() {
            return true;
        }

        @Override
        public synchronized Map<String, Object> snapshot() {
            state.put("modelExecutor", modelExecutor);
            state.put("dataExecutors", dataExecutors);
            return state;
        }

        @Override
        public synchronized void restore(Map<String, Object> map) {
            // Executors are restored automatically by Siddhi framework
        }
    }
}
