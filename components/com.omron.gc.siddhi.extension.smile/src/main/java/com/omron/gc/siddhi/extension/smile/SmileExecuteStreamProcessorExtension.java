package com.omron.gc.siddhi.extension.smile;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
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
import io.siddhi.core.exception.SiddhiAppRuntimeException;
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

import javax.print.DocFlavor.STRING;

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
    private static final Gson gson = new Gson();
    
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
        
        // Handle varargs: if method has varargs and we have fewer arguments than fixed params,
        // we need to pad with empty arrays for varargs parameters
        Object[] finalArgs = handleVarargs(algoInstance.method, convertedInput);
        
        // Invoke the method
        logger.debug("Executing {} method: {} with {} parameters", 
                    isStatic ? "static" : "instance",
                    algoInstance.method.getName(), 
                    finalArgs.length);
        
        return algoInstance.method.invoke(instance, finalArgs);
    }

    /**
     * Handles varargs by padding missing arguments with appropriate empty arrays.
     */
    private Object[] handleVarargs(Method method, Object[] providedArgs) {
        if (!method.isVarArgs()) {
            return providedArgs;  // No varargs, return as-is
        }
        
        Class<?>[] paramTypes = method.getParameterTypes();
        int fixedParamCount = paramTypes.length - 1;  // Last param is varargs
        
        // If we have enough arguments, no padding needed
        if (providedArgs.length < fixedParamCount) {
            throw new SiddhiAppRuntimeException("params not enough: need " + fixedParamCount + " , receive " + providedArgs.length + " 个");
        }

        if (providedArgs.length >= paramTypes.length) {
            return providedArgs;
        }else{
            Object[] finalArgs = new Object[paramTypes.length];
            System.arraycopy(providedArgs, 0, finalArgs, 0, fixedParamCount);

            // 可变参数不传 → 赋值 空数组（不是null！）
            Class<?> varArgType = paramTypes[fixedParamCount].getComponentType();
            finalArgs[fixedParamCount] = java.lang.reflect.Array.newInstance(varArgType, 0);

            logger.debug("自动补齐可变参数：固定参数{}个，传入{}个 → 补齐为空数组", fixedParamCount, providedArgs.length);
            return finalArgs;
        }        
    }

    /**
     * Converts input data to match the target method's parameter types.
     * Uses Gson for smart type conversion.
     */
    private Object[] convertInputData(Object[] inputData, Method method) {
        Class<?>[] paramTypes = method.getParameterTypes();
        Object[] converted = new Object[inputData.length];
        
        for (int i = 0; i < inputData.length && i < paramTypes.length; i++) {
            converted[i] = convertValue(inputData[i], paramTypes[i]);
        }
        
        return converted;
    }

    /**
     * Converts a single value to the target type.
     * Handles string-to-array conversion using Gson.
     */
    private Object convertValue(Object value, Class<?> targetType) {
        if (value == null) {
            return null;
        }
        
        // If already the correct type, return as-is
        if (targetType.isInstance(value)) {
            return value;
        }
        
        // Handle string to array conversion
        if (value instanceof String) {
            String strValue = ((String) value).trim();
            
            // Check if it's an array representation
            if (strValue.startsWith("[") && strValue.endsWith("]")) {
                try {
                    // Use Gson to parse and convert in one step
                    return gson.fromJson(strValue, targetType);
                } catch (Exception e) {
                    logger.warn("Failed to parse '{}' to {}: {}. Using original value.", 
                               strValue, targetType.getSimpleName(), e.getMessage());
                }
            } else {
                // Try basic type conversion
                try {
                    return gson.fromJson(strValue, targetType);
                } catch (Exception e) {
                    logger.warn("Failed to convert '{}' to {}: {}", 
                               strValue, targetType.getSimpleName(), e.getMessage());
                }
            }
        }
        
        // Return original value if conversion fails
        return value;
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
            // Load JSON configuration
            JsonObject configJson = loadConfigJson(configPath);
            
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
            // if (dataObj.has("parameters")) {
            //     JsonArray params = dataObj.getAsJsonArray("parameters");
            //     paramTypes = new Class<?>[params.size()];
            //     for (int i = 0; i < params.size(); i++) {
            //         String invokeType = params.get(i).getAsJsonObject().get("invokeType").getAsString();
            //         paramTypes[i] = parseTypeSignature(invokeType);
            //     }
            // }
            
            // Load class
            Class<?> clazz = Class.forName(className);
            
            // Find the most appropriate method
            Method method = findBestMatchingMethod(clazz, methodName, paramTypes);
            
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
            // Count dimensions by counting '[' characters
            int dimensions = 0;
            for (char c : typeSignature.toCharArray()) {
                if (c == '[') {
                    dimensions++;
                }
            }
            
            // Extract base type (remove all brackets)
            String baseTypeName = typeSignature.replace("[", "").replace("]", "");
            Class<?> baseClass = parseBaseType(baseTypeName);
            
            // Build array type using reflection
            Class<?> arrayType = baseClass;
            for (int i = 0; i < dimensions; i++) {
                arrayType = java.lang.reflect.Array.newInstance(arrayType, 0).getClass();
            }
            
            return arrayType;
        }
        
        // Handle base types
        return parseBaseType(typeSignature);
    }

    /**
     * Parses a base type (non-array) to Class object.
     */
    private Class<?> parseBaseType(String typeName) throws ClassNotFoundException {
        switch (typeName.toLowerCase().trim()) {
            case "int":
            case "integer":
                return int.class;
            case "double":
                return double.class;
            case "float":
                return float.class;
            case "long":
                return long.class;
            case "boolean":
                return boolean.class;
            case "string":
                return String.class;
            case "object":
                return Object.class;
            default:
                // Try to load as class name
                return Class.forName(typeName);
        }
    }

    /**
     * Finds the best matching method based on name and parameter types.
     * Handles method overloading intelligently.
     */
    private Method findBestMatchingMethod(Class<?> clazz, String methodName, Class<?>[] expectedParamTypes) {
        // Get all methods with matching name
        List<Method> candidates = new ArrayList<>();
        for (Method method : clazz.getMethods()) {
            if (method.getName().equals(methodName)) {
                candidates.add(method);
            }
        }
        
        if (candidates.isEmpty()) {
            return null;
        }
        
        // If no parameter types specified, prefer the simplest method (fewest params)
        if (expectedParamTypes == null || expectedParamTypes.length == 0) {
            candidates.sort((m1, m2) -> Integer.compare(m1.getParameterCount(), m2.getParameterCount()));
            return candidates.get(0);
        }
        
        // Find exact match first
        for (Method method : candidates) {
            if (Arrays.equals(method.getParameterTypes(), expectedParamTypes)) {
                return method;
            }
        }
        
        // Find compatible match (considering type promotion and varargs)
        Method bestMatch = null;
        int bestScore = -1;
        
        for (Method method : candidates) {
            int score = calculateCompatibilityScore(method, expectedParamTypes);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = method;
            }
        }
        
        return bestScore > 0 ? bestMatch : null;
    }

    /**
     * Calculates compatibility score between method parameters and expected types.
     * Higher score = better match. Returns -1 if incompatible.
     */
    private int calculateCompatibilityScore(Method method, Class<?>[] expectedTypes) {
        Class<?>[] paramTypes = method.getParameterTypes();
        
        // Handle varargs
        if (method.isVarArgs()) {
            // For varargs, check if we have at least the required fixed parameters
            int fixedParams = paramTypes.length - 1;
            if (expectedTypes.length < fixedParams) {
                return -1;  // Not enough arguments
            }
            
            // Check fixed parameters
            int score = 0;
            for (int i = 0; i < fixedParams; i++) {
                int paramScore = calculateTypeCompatibility(paramTypes[i], expectedTypes[i]);
                if (paramScore == -1) {
                    return -1;
                }
                score += paramScore;
            }
            
            // Varargs can accept any number of remaining arguments
            return score + 10;  // Bonus for varargs flexibility
        }
        
        // Non-varargs: must match exactly
        if (paramTypes.length != expectedTypes.length) {
            return -1;
        }
        
        int score = 0;
        for (int i = 0; i < paramTypes.length; i++) {
            int paramScore = calculateTypeCompatibility(paramTypes[i], expectedTypes[i]);
            if (paramScore == -1) {
                return -1;
            }
            score += paramScore;
        }
        
        return score;
    }

    /**
     * Calculates type compatibility score.
     * 100 = exact match, 50 = compatible (promotion), -1 = incompatible
     */
    private int calculateTypeCompatibility(Class<?> expected, Class<?> actual) {
        // Exact match
        if (expected == actual) {
            return 100;
        }
        
        // Primitive widening conversions
        if (expected == double.class && (actual == float.class || actual == int.class || actual == long.class)) {
            return 50;
        }
        if (expected == float.class && (actual == int.class || actual == long.class)) {
            return 50;
        }
        if (expected == long.class && actual == int.class) {
            return 50;
        }
        
        // Autoboxing
        if (expected == Integer.class && actual == int.class) return 90;
        if (expected == Double.class && actual == double.class) return 90;
        if (expected == Float.class && actual == float.class) return 90;
        if (expected == Long.class && actual == long.class) return 90;
        if (expected == Boolean.class && actual == boolean.class) return 90;
        
        // Inheritance
        if (expected.isAssignableFrom(actual)) {
            return 80;
        }
        
        return -1;  // Incompatible
    }

    /**
     * Loads JSON configuration from file or resource.
     * Supports both absolute and relative paths.
     * For relative paths in Karaf environment, looks in KARAF_HOME/etc/jsons/ directory.
     */
    private JsonObject loadConfigJson(String configPath) {
        try {
            // Check if it's an absolute path
            java.io.File configFile = new java.io.File(configPath);
            
            // If not absolute path, try to resolve relative path
            if (!configFile.isAbsolute()) {
                // Try Karaf home directory first (for Karaf deployment)
                String karafHome = System.getProperty("karaf.home");
                if (karafHome != null && !karafHome.isEmpty()) {
                    java.io.File karafConfigFile = new java.io.File(karafHome, "etc/jsons/" + configPath);
                    if (karafConfigFile.exists()) {
                        configFile = karafConfigFile;
                        logger.debug("Loaded config from Karaf etc/jsons: {}", configFile.getAbsolutePath());
                    }
                }
                
                // If still not found, try classpath resource
                if (!configFile.exists()) {
                    java.io.InputStream is = getClass().getClassLoader().getResourceAsStream(configPath);
                    if (is != null) {
                        java.util.Scanner scanner = new java.util.Scanner(is, "UTF-8");
                        String jsonStr = scanner.useDelimiter("\\A").next();
                        scanner.close();
                        return new com.google.gson.Gson().fromJson(jsonStr, JsonObject.class);
                    }
                }
            }
            
            // Load as file (absolute path or resolved relative path)
            if (configFile.exists()) {
                java.nio.file.Path path = configFile.toPath();
                String jsonStr = new String(java.nio.file.Files.readAllBytes(path), "UTF-8");
                return new com.google.gson.Gson().fromJson(jsonStr, JsonObject.class);
            }
            
            throw new RuntimeException("Configuration file not found: " + configPath + 
                                     " (tried: absolute path, Karaf etc/jsons/, and classpath)");
            
        } catch (Exception e) {
            throw new RuntimeException("Failed to load config: " + configPath, e);
        }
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
