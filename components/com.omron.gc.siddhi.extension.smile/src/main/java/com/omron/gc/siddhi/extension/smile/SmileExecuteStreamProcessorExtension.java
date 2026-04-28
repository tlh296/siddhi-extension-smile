package com.omron.gc.siddhi.extension.smile;

import com.google.gson.JsonObject;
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
import io.siddhi.core.executor.ConstantExpressionExecutor;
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
import java.util.Arrays;
import java.util.List;

import com.omron.gc.siddhi.extension.smile.utils.ArrayTypeParserUtil;
import com.omron.gc.siddhi.extension.smile.utils.ConfigLoaderUtil;
import com.omron.gc.siddhi.extension.smile.utils.MethodMatcherUtil;
import com.omron.gc.siddhi.extension.smile.utils.TypeSystemUtil;

/**
 * Simplified Smile algorithm executor.
 * Loads algorithm configuration from JSON and executes the specified method with input data.
 * 
 * Key features:
 * - Simple configuration via JSON file
 * - Smart type conversion using Gson (supports arrays as strings)
 * - Dynamic method matching based on input types
 * - Clean output handling
 */
@Extension(
        name = "execute",
        namespace = "smile",
        description = "Executes Smile algorithms based on JSON configuration. " +
                "Simplifies algorithm invocation with automatic type conversion and method matching.",
        parameters = {
                @Parameter(name = "config.path",
                        description = "Path to the algorithm configuration JSON file or the configuration object.",
                        type = {DataType.STRING, DataType.OBJECT},
                        dynamic = false,
                        optional = false),
                @Parameter(name = "input.data",
                        description = "Input data for the algorithm. Can be single values or arrays as strings " +
                                "(e.g., '[1.0, 2.0, 3.0]' for double[], '[[1.0, 2.0]]' for double[][]).",
                        type = {DataType.OBJECT, DataType.STRING, DataType.INT, DataType.LONG, 
                               DataType.FLOAT, DataType.DOUBLE, DataType.BOOL},
                        dynamic = true,
                        optional = true,
                        defaultValue = "null")
        },
        parameterOverloads = {
                @ParameterOverload(parameterNames = {"config.path"}),
                @ParameterOverload(parameterNames = {"config.path", "input.data"}),
                @ParameterOverload(parameterNames = {"config.path", "input.data", "..."})
        },
        returnAttributes = {
                @ReturnAttribute(
                        name = "result",
                        description = "The result of the algorithm execution.",
                        type = {DataType.OBJECT}
                )
        },
        examples = {
                @Example(
                        syntax = "define stream InputStream (configPath string, data string);\n" +
                                "from InputStream#smile:execute(configPath, data)\n" +
                                "select result\n" +
                                "insert into OutputStream;",
                        description = "Execute a Smile algorithm with configuration from JSON file."
                ),
                @Example(
                        syntax = "from InputStream#smile:execute('PCA.json', '[[1.0, 2.0], [3.0, 4.0]]')\n" +
                                "select result\n" +
                                "insert into OutputStream;",
                        description = "Execute PCA algorithm with 2D array input."
                )
        }
)
public class SmileExecuteStreamProcessorExtension extends StreamProcessor<SmileExecuteStreamProcessorExtension.ExtensionState> {

    private static final Logger logger = LoggerFactory.getLogger(SmileExecuteStreamProcessorExtension.class);
    
    private List<Attribute> returnAttributes;
    private ExpressionExecutor configExecutor;
    private List<ExpressionExecutor> dataExecutors;

    @Override
    public void start() {
        // No startup logic needed
    }

    @Override
    public void stop() {
        // Cleanup if needed
    }

    @Override
    protected void process(ComplexEventChunk<StreamEvent> complexEventChunk, Processor processor,
                          StreamEventCloner streamEventCloner, ComplexEventPopulater complexEventPopulater,
                          ExtensionState extensionState) {
        
        while (complexEventChunk.hasNext()) {
            StreamEvent streamEvent = complexEventChunk.next();
            complexEventChunk.remove();
            
            try {
                // Get algorithm instance
                AlgorithmInstance algoInstance = extensionState.algorithmInstance;
                
                // Collect input data
                Object[] inputData = new Object[dataExecutors.size()];
                for (int i = 0; i < dataExecutors.size(); i++) {
                    inputData[i] = dataExecutors.get(i).execute(streamEvent);
                }
                
                // Execute algorithm with smart type conversion
                Object result = executeAlgorithm(algoInstance, inputData);
                
                // Create output event
                StreamEvent outputEvent = streamEventCloner.copyStreamEvent(streamEvent);
                Object[] outputData = new Object[]{result};
                complexEventPopulater.populateComplexEvent(outputEvent, outputData);
                
                // Send to next processor - add to chunk
                ComplexEventChunk<StreamEvent> outputChunk = new ComplexEventChunk<>();
                outputChunk.add(outputEvent);
                nextProcessor.process(outputChunk);
                
            } catch (Exception e) {
                logger.error("Error executing Smile algorithm: {}", e.getMessage(), e);
                throw new RuntimeException("Failed to execute Smile algorithm: " + e.getMessage(), e);
            }
        }
        
        // Pass events to next processor
        if (complexEventChunk.getFirst() != null) {
            nextProcessor.process(complexEventChunk);
        }
    }

    /**
     * Executes the algorithm with input data, performing smart type conversion.
     * Supports both static methods and instance methods, including varargs.
     */
    private Object executeAlgorithm(AlgorithmInstance algoInstance, Object[] inputData) throws Exception {
        // Convert input data to match method parameter types
        Object[] convertedInput = convertInputData(inputData, algoInstance.method);
        
        // Check if method is static
        boolean isStatic = java.lang.reflect.Modifier.isStatic(algoInstance.method.getModifiers());
        
        Object instance = null;
        if (!isStatic) {
            // For non-static methods, create a new instance
            instance = algoInstance.createNewInstance();
        }
        
        // Handle varargs
        Object[] finalArgs = MethodMatcherUtil.handleVarargs(algoInstance.method, convertedInput);
        
        // Invoke the method
        logger.debug("Executing {} method: {} with {} parameters", 
                    isStatic ? "static" : "instance",
                    algoInstance.method.getName(), 
                    finalArgs.length);
        
        return algoInstance.method.invoke(instance, finalArgs);
    }

    /**
     * Converts input data to match the target method's parameter types.
     */
    private Object[] convertInputData(Object[] inputData, Method method) {
        Class<?>[] paramTypes = method.getParameterTypes();
        Object[] converted = new Object[inputData.length];
        
        for (int i = 0; i < inputData.length && i < paramTypes.length; i++) {
            converted[i] = ArrayTypeParserUtil.parseAndConvertValue(inputData[i], paramTypes[i]);
        }
        
        return converted;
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
        
        // First parameter is config path (must be constant)
        configExecutor = attributeExpressionExecutors[0];
        if (!(configExecutor instanceof ConstantExpressionExecutor)) {
            throw new SiddhiAppValidationException(
                "Smile algorithm's config.path parameter must be a constant string");
        }
        
        String configPath = (String) ((ConstantExpressionExecutor) configExecutor).getValue();
        
        // Remaining parameters are input data
        dataExecutors = new ArrayList<>();
        for (int i = 1; i < attributeExpressionExecutors.length; i++) {
            dataExecutors.add(attributeExpressionExecutors[i]);
        }
        
        // Load algorithm configuration and create instance
        AlgorithmInstance algoInstance = loadAlgorithm(configPath);
        
        // Set return attributes
        returnAttributes = new ArrayList<>();
        returnAttributes.add(new Attribute("result", Attribute.Type.OBJECT));
        
        // Return state factory
        return () -> new ExtensionState(algoInstance);
    }

    /**
     * Loads algorithm configuration from file.
     * Returns an AlgorithmInstance that can create new algorithm instances on demand.
     */
    private AlgorithmInstance loadAlgorithm(String configPath) {
        try {
            // Load and parse config directly
            AlgorithmConfig config = loadAndParseConfig(configPath);
            
            // Create an AlgorithmInstance that holds the class and method
            AlgorithmInstance algoInstance = new AlgorithmInstance(config.method, config.className, config.clazz);
            logger.debug("Prepared algorithm instance for: {}", configPath);
            return algoInstance;
        } catch (Exception e) {
            throw new RuntimeException("Failed to prepare algorithm from: " + configPath, e);
        }
    }

    /**
     * Loads and parses the JSON configuration file.
     */
    private AlgorithmConfig loadAndParseConfig(String configPath) {
        try {
            // Use utility to load JSON configuration
            JsonObject configJson = ConfigLoaderUtil.loadConfigJson(configPath);
            
            // Extract algorithm details
            JsonObject dataObj = configJson.getAsJsonObject("data");
            String className = dataObj.get("className").getAsString();
            String methodName = dataObj.get("methodName").getAsString();
            String fullMethodName = dataObj.get("fullMethodName").getAsString();

            int leftParen = fullMethodName.indexOf('(');
            int rightParen = fullMethodName.indexOf(')');
            String paramsStr = fullMethodName.substring(leftParen + 1, rightParen);
            
            // Extract parameter types if specified
            Class<?>[] paramTypes = null;

            if (paramsStr.isEmpty()) {
                paramTypes = new Class<?>[0];
            } else{               
                String[] paramTypeNames = paramsStr.split(",");
                paramTypes = new Class<?>[paramTypeNames.length];
                for (int i = 0; i < paramTypeNames.length; i++) {
                    String type = paramTypeNames[i].trim();
                    paramTypes[i] = parseTypeSignature(type);
                }
            }
            
            // Load class
            Class<?> clazz = Class.forName(className);
            
            // Find the most appropriate method using utility
            Method method = MethodMatcherUtil.findBestMatchingMethod(clazz, methodName, 
                                                                       paramTypes != null ? paramTypes.length : 0, 
                                                                       paramTypes);
            
            if (method == null) {
                throw new RuntimeException(
                    "No matching method found: " + methodName + 
                    (paramTypes != null ? " with parameters " + Arrays.toString(paramTypes) : "") +
                    " in class: " + className);
            }
            
            logger.info("Loaded algorithm configuration: {} with method: {} ({})", className, methodName, method.toGenericString());
            return new AlgorithmConfig(className, methodName, clazz, method);
            
        } catch (Exception e) {
            throw new RuntimeException("Failed to load algorithm config from: " + configPath, e);
        }
    }

    /**
     * Parses a type signature string to Class object.
     * Supports: double, int, String, double[], double[][], etc.
     */
    private Class<?> parseTypeSignature(String typeSignature) throws ClassNotFoundException {
        // Handle array types - count the number of [] pairs
        if (typeSignature.contains("[")) {
            int dimensions = ArrayTypeParserUtil.countArrayDimensions(typeSignature);
            
            // Extract base type (remove all brackets)
            String baseTypeName = typeSignature.replace("[", "").replace("]", "");
            Class<?> baseClass = TypeSystemUtil.parseBaseType(baseTypeName);
            
            // Build array type using reflection
            return ArrayTypeParserUtil.buildArrayType(baseClass, dimensions);
        }
        
        // Handle base types
        return TypeSystemUtil.parseBaseType(typeSignature);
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
     * Gets the extension name for documentation.
     */
    public static String getExtensionName() {
        return "smile:algorithm";
    }

    /**
     * Represents a loaded algorithm configuration with its method.
     * Instance is created per execution for thread safety.
     */
    private static class AlgorithmInstance {
        final Method method;
        final String className;
        final Class<?> clazz;
        
        AlgorithmInstance(Method method, String className, Class<?> clazz) {
            this.method = method;
            this.className = className;
            this.clazz = clazz;
        }
        
        /**
         * Creates a new instance of the algorithm for thread-safe execution.
         */
        Object createNewInstance() throws Exception {
            return clazz.getDeclaredConstructor().newInstance();
        }
    }

    /**
     * Holds parsed configuration details.
     */
    private static class AlgorithmConfig {
        final String className;
        final String methodName;
        final Class<?> clazz;
        final Method method;

        AlgorithmConfig(String className, String methodName, Class<?> clazz, Method method) {
            this.className = className;
            this.methodName = methodName;
            this.clazz = clazz;
            this.method = method;
        }
    }

    /**
     * Extension state holding the algorithm instance.
     */
    static class ExtensionState extends State {
        final AlgorithmInstance algorithmInstance;
        
        ExtensionState(AlgorithmInstance algorithmInstance) {
            this.algorithmInstance = algorithmInstance;
        }
        
        @Override
        public boolean canDestroy() {
            return true;
        }
        
        @Override
        public java.util.Map<String, Object> snapshot() {
            // State doesn't need to be snapshotted (algorithm is cached)
            return new java.util.HashMap<>();
        }
        
        @Override
        public void restore(java.util.Map<String, Object> map) {
            // No restoration needed
        }
    }
}
