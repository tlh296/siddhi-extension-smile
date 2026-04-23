package com.omron.gc.siddhi.extension.smile;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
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

import java.io.File;
import java.io.FileInputStream;
import java.io.ObjectInputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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
    
    // Gson instance for JSON parsing and type conversion
    private static final Gson gson = new Gson();

    // Cache for loaded models to avoid repeated file I/O
    private static final ConcurrentHashMap<String, Object> modelCache = new ConcurrentHashMap<>();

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

                    // Load model if it's a file path
                    Object modelObject = loadModelIfNeeded(modelOrPath);
                    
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
     * Parses input data from executors, handling string-to-array conversion and type matching.
     *
     * @param dataExecutors List of data expression executors
     * @param streamEvent   Current stream event
     * @param targetMethod  The target method to match parameter types
     * @return Array of parsed and type-converted input data objects
     */
    private Object[] parseInputData(List<ExpressionExecutor> dataExecutors, StreamEvent streamEvent, Method targetMethod) {
        if (dataExecutors == null || dataExecutors.isEmpty()) {
            return new Object[0];
        }

        // Get target parameter types from the method
        Class<?>[] paramTypes = targetMethod.getParameterTypes();
        
        Object[] results = new Object[dataExecutors.size()];
        for (int i = 0; i < dataExecutors.size(); i++) {
            Object value = dataExecutors.get(i).execute(streamEvent);
            
            // Determine target type for this parameter
            Class<?> targetType = (i < paramTypes.length) ? paramTypes[i] : Object.class;
            
            // Parse and convert to target type
            results[i] = parseAndConvertValue(value, targetType);
        }
        return results;
    }

    /**
     * Parses a value and converts it to the target type.
     * Handles string-to-array conversion with proper type casting.
     *
     * @param value      The raw value
     * @param targetType The target parameter type
     * @return Converted value matching the target type
     */
    private Object parseAndConvertValue(Object value, Class<?> targetType) {
        if (value == null) {
            return null;
        }

        // If it's already the target type, return as-is
        if (targetType.isInstance(value)) {
            return value;
        }

        // If it's a string, check if it needs parsing and type conversion
        if (value instanceof String) {
            String strValue = ((String) value).trim();
            
            // Check if it looks like an array: starts with '[' and ends with ']'
            if (strValue.startsWith("[") && strValue.endsWith("]")) {
                try {
                    // Try to parse based on target type
                    return parseStringToArray(strValue, targetType);
                } catch (Exception e) {
                    logger.warn("Failed to parse string '{}' to target type {}: {}", 
                               strValue, targetType.getSimpleName(), e.getMessage());
                    // Return original string if parsing fails
                    return value;
                }
            }
            
            // For non-array strings, try basic type conversion
            return convertBasicType(strValue, targetType);
        }

        // For non-string values, try type conversion
        return convertToTargetType(value, targetType);
    }

    /**
     * Parses a string representation to an array of the specified target type using Gson.
     * Supports automatic type conversion for various array types.
     *
     * @param arrayStr   The string representation (e.g., "[1.0, 2.0, 3.0]" or "[[1.0, 2.0], [3.0, 4.0]]")
     * @param targetType The target array type (e.g., double[].class, int[][].class)
     * @return Parsed and type-converted array
     */
    private Object parseStringToArray(String arrayStr, Class<?> targetType) {
        try {
            // Use Gson to parse and convert in one step
            // Gson handles both 1D and 2D arrays automatically
            return gson.fromJson(arrayStr, targetType);
        } catch (JsonSyntaxException e) {
            logger.warn("Failed to parse '{}' to {} using Gson: {}. Falling back to manual parsing.", 
                       arrayStr, targetType.getSimpleName(), e.getMessage());
            
            // Fallback to manual parsing if Gson fails
            return parseStringToArrayManual(arrayStr, targetType);
        } catch (Exception e) {
            logger.error("Unexpected error during Gson parsing: {}", e.getMessage(), e);
            throw new IllegalArgumentException("Failed to parse array string: " + arrayStr, e);
        }
    }

    /**
     * Manual fallback parsing method (kept for backward compatibility and edge cases).
     * Supports arrays of any dimension by recursively parsing.
     */
    private Object parseStringToArrayManual(String arrayStr, Class<?> targetType) {
        try {
            // For non-array types or basic types, use direct conversion
            if (!targetType.isArray()) {
                return convertBasicType(arrayStr, targetType);
            }
            
            // For array types, determine the dimension and base type
            int dimensions = countArrayDimensions(arrayStr);
            Class<?> baseType = getBaseComponentType(targetType);
            
            // Parse based on dimension
            if (dimensions == 1) {
                return parseOneDimensionalArray(arrayStr, baseType);
            } else if (dimensions == 2) {
                return parseTwoDimensionalArray(arrayStr, baseType);
            } else if (dimensions >= 3) {
                // For 3D and higher, use recursive parsing
                return parseMultiDimensionalArray(arrayStr, baseType, dimensions);
            }
            
            // Fallback
            return parseDoubleArray(arrayStr);
        } catch (Exception e) {
            logger.error("Manual parsing failed: {}", e.getMessage(), e);
            throw new IllegalArgumentException("Failed to manually parse array: " + arrayStr, e);
        }
    }

    /**
     * Gets the base component type of an array type.
     * E.g., double[][][] -> double.class
     */
    private Class<?> getBaseComponentType(Class<?> arrayType) {
        Class<?> current = arrayType;
        while (current.isArray()) {
            current = current.getComponentType();
        }
        return current;
    }

    /**
     * Parses a one-dimensional array string.
     */
    private Object parseOneDimensionalArray(String arrayStr, Class<?> baseType) {
        if (baseType == double.class || baseType == Double.class) {
            return parseDoubleArray(arrayStr);
        } else if (baseType == float.class || baseType == Float.class) {
            return convertToFloatArray(parseDoubleArray(arrayStr));
        } else if (baseType == int.class || baseType == Integer.class) {
            return convertToIntArray(parseDoubleArray(arrayStr));
        } else if (baseType == long.class || baseType == Long.class) {
            return convertToLongArray(parseDoubleArray(arrayStr));
        } else if (baseType == boolean.class || baseType == Boolean.class) {
            return parseBooleanArray(arrayStr);
        } else if (baseType == String.class) {
            return parseStringArray(arrayStr);
        }
        return parseDoubleArray(arrayStr);
    }

    /**
     * Parses a two-dimensional array string.
     */
    private Object parseTwoDimensionalArray(String arrayStr, Class<?> baseType) {
        double[][] doubleArray = parseDouble2DArray(arrayStr);
        
        if (baseType == double.class || baseType == Double.class) {
            return doubleArray;
        } else if (baseType == float.class || baseType == Float.class) {
            return convertToFloat2DArray(doubleArray);
        } else if (baseType == int.class || baseType == Integer.class) {
            return convertToInt2DArray(doubleArray);
        } else if (baseType == long.class || baseType == Long.class) {
            return convertToLong2DArray(doubleArray);
        }
        return doubleArray;
    }

    /**
     * Parses multi-dimensional arrays (3D and higher) using recursive approach.
     * Note: This is a simplified implementation. For production use, Gson is preferred.
     */
    private Object parseMultiDimensionalArray(String arrayStr, Class<?> baseType, int dimensions) {
        logger.warn("Manual parsing of {}D arrays is limited. Consider using Gson or simplifying input.", dimensions);
        // For 3D+ arrays, strongly recommend using Gson (the primary path)
        // This fallback is minimal and may not handle all edge cases
        return parseDoubleNDimensionalArray(arrayStr, dimensions);
    }

    /**
     * Generic N-dimensional array parser (fallback for high dimensions).
     * Uses Gson internally for reliability.
     */
    private Object parseDoubleNDimensionalArray(String arrayStr, int dimensions) {
        // For high dimensions, even manual fallback uses Gson for reliability
        try {
            Class<?> arrayType = buildArrayType(double.class, dimensions);
            return gson.fromJson(arrayStr, arrayType);
        } catch (Exception e) {
            logger.error("Even Gson failed for {}D array: {}", dimensions, e.getMessage());
            throw new IllegalArgumentException("Cannot parse " + dimensions + "D array: " + arrayStr, e);
        }
    }

    /**
     * Converts a double[] to float[]
     */
    private float[] convertToFloatArray(double[] doubleArray) {
        float[] result = new float[doubleArray.length];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = (float) doubleArray[i];
        }
        return result;
    }

    /**
     * Converts a double[] to int[]
     */
    private int[] convertToIntArray(double[] doubleArray) {
        int[] result = new int[doubleArray.length];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = (int) doubleArray[i];
        }
        return result;
    }

    /**
     * Converts a double[] to long[]
     */
    private long[] convertToLongArray(double[] doubleArray) {
        long[] result = new long[doubleArray.length];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = (long) doubleArray[i];
        }
        return result;
    }

    /**
     * Converts a double[][] to float[][]
     */
    private float[][] convertToFloat2DArray(double[][] doubleArray) {
        float[][] result = new float[doubleArray.length][];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = convertToFloatArray(doubleArray[i]);
        }
        return result;
    }

    /**
     * Converts a double[][] to int[][]
     */
    private int[][] convertToInt2DArray(double[][] doubleArray) {
        int[][] result = new int[doubleArray.length][];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = convertToIntArray(doubleArray[i]);
        }
        return result;
    }

    /**
     * Converts a double[][] to long[][]
     */
    private long[][] convertToLong2DArray(double[][] doubleArray) {
        long[][] result = new long[doubleArray.length][];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = convertToLongArray(doubleArray[i]);
        }
        return result;
    }

    /**
     * Parses a string representation of a boolean array.
     * Example: "[true, false, true]" -> boolean[]{true, false, true}
     */
    private boolean[] parseBooleanArray(String arrayStr) {
        String content = arrayStr.substring(1, arrayStr.length() - 1).trim();
        if (content.isEmpty()) {
            return new boolean[0];
        }
        
        String[] parts = content.split(",");
        boolean[] result = new boolean[parts.length];
        for (int i = 0; i < parts.length; i++) {
            result[i] = Boolean.parseBoolean(parts[i].trim());
        }
        return result;
    }

    /**
     * Parses a string representation of a String array.
     * Example: "["a", "b", "c"]" -> String[]{"a", "b", "c"}
     */
    private String[] parseStringArray(String arrayStr) {
        String content = arrayStr.substring(1, arrayStr.length() - 1).trim();
        if (content.isEmpty()) {
            return new String[0];
        }
        
        // Simple split by comma (doesn't handle commas inside quotes)
        String[] parts = content.split(",");
        String[] result = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].trim();
            // Remove surrounding quotes if present
            if (part.startsWith("\"") && part.endsWith("\"")) {
                part = part.substring(1, part.length() - 1);
            } else if (part.startsWith("'") && part.endsWith("'")) {
                part = part.substring(1, part.length() - 1);
            }
            result[i] = part;
        }
        return result;
    }

    /**
     * Converts basic types from string using Gson (for non-array parameters)
     */
    private Object convertBasicType(String strValue, Class<?> targetType) {
        try {
            // Use Gson for type conversion - it handles edge cases better
            return gson.fromJson(strValue, targetType);
        } catch (Exception e) {
            logger.warn("Gson conversion failed for '{}' to {}: {}. Using manual conversion.", 
                       strValue, targetType.getSimpleName(), e.getMessage());
            
            // Fallback to manual conversion
            try {
                if (targetType == Integer.class || targetType == int.class) {
                    return Integer.parseInt(strValue);
                } else if (targetType == Long.class || targetType == long.class) {
                    return Long.parseLong(strValue);
                } else if (targetType == Float.class || targetType == float.class) {
                    return Float.parseFloat(strValue);
                } else if (targetType == Double.class || targetType == double.class) {
                    return Double.parseDouble(strValue);
                } else if (targetType == Boolean.class || targetType == boolean.class) {
                    return Boolean.parseBoolean(strValue);
                } else if (targetType == Short.class || targetType == short.class) {
                    return Short.parseShort(strValue);
                } else if (targetType == Byte.class || targetType == byte.class) {
                    return Byte.parseByte(strValue);
                }
            } catch (NumberFormatException ex) {
                logger.error("Manual conversion also failed for '{}' to {}", strValue, targetType.getSimpleName());
            }
            return strValue;
        }
    }

    /**
     * Converts a value to the target type (for non-string values)
     */
    private Object convertToTargetType(Object value, Class<?> targetType) {
        if (value == null || targetType.isInstance(value)) {
            return value;
        }
        
        // Numeric conversions
        if (value instanceof Number) {
            Number num = (Number) value;
            if (targetType == Integer.class || targetType == int.class) {
                return num.intValue();
            } else if (targetType == Long.class || targetType == long.class) {
                return num.longValue();
            } else if (targetType == Float.class || targetType == float.class) {
                return num.floatValue();
            } else if (targetType == Double.class || targetType == double.class) {
                return num.doubleValue();
            } else if (targetType == Short.class || targetType == short.class) {
                return num.shortValue();
            } else if (targetType == Byte.class || targetType == byte.class) {
                return num.byteValue();
            }
        }
        
        return value;
    }

    /**
     * Parses a string representation of a double array.
     * Example: "[1.0, 2.0, 3.0]" -> double[]{1.0, 2.0, 3.0}
     *
     * @param arrayStr The string representation
     * @return Parsed double array
     */
    private double[] parseDoubleArray(String arrayStr) {
        // Remove brackets and whitespace
        String content = arrayStr.substring(1, arrayStr.length() - 1).trim();
        
        if (content.isEmpty()) {
            return new double[0];
        }

        // Split by comma
        String[] parts = content.split(",");
        double[] result = new double[parts.length];
        
        for (int i = 0; i < parts.length; i++) {
            result[i] = Double.parseDouble(parts[i].trim());
        }
        
        return result;
    }

    /**
     * Parses a string representation of a 2D double array.
     * Example: "[[1.0, 2.0], [3.0, 4.0]]" -> double[][]{{1.0, 2.0}, {3.0, 4.0}}
     *
     * @param arrayStr The string representation
     * @return Parsed 2D double array
     */
    private double[][] parseDouble2DArray(String arrayStr) {
        // Remove outer brackets
        String content = arrayStr.trim();
        if (content.startsWith("[")) {
            content = content.substring(1);
        }
        if (content.endsWith("]")) {
            content = content.substring(0, content.length() - 1);
        }
        content = content.trim();

        // Split by "]," to get individual arrays
        // We need to handle this carefully
        List<double[]> rows = new ArrayList<>();
        int depth = 0;
        int start = 0;
        
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    // Found complete inner array
                    String rowStr = content.substring(start, i + 1);
                    rows.add(parseDoubleArray(rowStr));
                    start = i + 1;
                    // Skip comma if present
                    if (i + 1 < content.length() && content.charAt(i + 1) == ',') {
                        start = i + 2;
                        i++;
                    }
                }
            }
        }

        // Convert list to array
        double[][] result = new double[rows.size()][];
        for (int i = 0; i < rows.size(); i++) {
            result[i] = rows.get(i);
        }
        
        return result;
    }

    /**
     * Loads model from file path if needed, otherwise returns the model object directly.
     * Uses caching to avoid repeated file I/O for the same model path.
     *
     * @param modelOrPath Either a model object or a file path string
     * @return The loaded model object
     */
    private Object loadModelIfNeeded(Object modelOrPath) throws Exception {
        // If it's already a model object (not a String), return it directly
        if (!(modelOrPath instanceof String)) {
            return modelOrPath;
        }

        String modelPath = (String) modelOrPath;
        
        // Check cache first
        if (modelCache.containsKey(modelPath)) {
            logger.debug("Using cached model from: {}", modelPath);
            return modelCache.get(modelPath);
        }

        // Load model from file
        logger.info("Loading model from file: {}", modelPath);
        Object model = loadModelFromFile(modelPath);
        
        // Cache the loaded model
        if (model != null) {
            modelCache.put(modelPath, model);
            logger.info("Model loaded and cached successfully from: {}", modelPath);
        }
        
        return model;
    }

    /**
     * Loads a serialized model from a file.
     * Supports Java serialization (.bin, .model, .ser files).
     *
     * @param filePath Path to the model file
     * @return The deserialized model object
     */
    private Object loadModelFromFile(String filePath) throws Exception {
        File modelFile = new File(filePath);
        
        if (!modelFile.exists()) {
            throw new IllegalArgumentException("Model file does not exist: " + filePath);
        }
        
        if (!modelFile.canRead()) {
            throw new IllegalArgumentException("Cannot read model file: " + filePath);
        }

        ObjectInputStream ois = null;
        try {
            FileInputStream fis = new FileInputStream(modelFile);
            ois = new ObjectInputStream(fis);
            Object model = ois.readObject();
            logger.debug("Successfully loaded model of type: {}", model.getClass().getName());
            return model;
        } finally {
            if (ois != null) {
                try {
                    ois.close();
                } catch (Exception e) {
                    logger.warn("Error closing ObjectInputStream: {}", e.getMessage());
                }
            }
        }
    }

    /**
     * Invokes the specified method on the model object with the given input data.
     * Automatically converts string arrays to the appropriate types based on method signature.
     *
     * @param model         The model object
     * @param inputDataArray The raw input data array (may contain strings that need conversion)
     * @param methodName    The method name to invoke
     * @return The prediction/transformation result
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
     *
     * @param model       The model object
     * @param inputData   The raw input data
     * @param method      The method to invoke
     * @return The result of the method invocation
     */
    private Object convertAndInvoke(Object model, Object[] inputData, Method method) throws Exception {
        Class<?>[] paramTypes = method.getParameterTypes();
        Object[] convertedArgs = new Object[inputData.length];
        
        for (int i = 0; i < inputData.length; i++) {
            Class<?> targetType = (i < paramTypes.length) ? paramTypes[i] : Object.class;
            convertedArgs[i] = parseAndConvertValue(inputData[i], targetType);
        }
        
        logger.debug("Invoking method {} on model of type {} with {} parameters", 
                     method.getName(), model.getClass().getName(), convertedArgs.length);
        return method.invoke(model, convertedArgs);
    }

    /**
     * Finds the appropriate method to invoke based on the method name and input data types.
     * Intelligently matches method signatures with actual parameter types, especially for arrays of different dimensions.
     *
     * @param clazz          The model class
     * @param methodName     The method name
     * @param inputDataArray The actual input data (may be strings that need parsing)
     * @return The best matching method, or null if not found
     */
    private Method findAppropriateMethod(Class<?> clazz, String methodName, Object[] inputDataArray) {
        // Get all methods with the given name and matching parameter count
        java.util.List<Method> candidates = new ArrayList<>();
        int paramCount = inputDataArray.length;
        
        for (Method method : clazz.getMethods()) {
            if (method.getName().equals(methodName) && method.getParameterCount() == paramCount) {
                candidates.add(method);
            }
        }
        
        if (candidates.isEmpty()) {
            return null;
        }
        
        // If only one candidate, return it
        if (candidates.size() == 1) {
            return candidates.get(0);
        }
        
        // Multiple candidates - need to match based on actual parameter types
        // Parse input data to determine their actual types (especially array dimensions)
        Class<?>[] actualParamTypes = inferParameterTypes(inputDataArray);
        
        // Find the best match based on type compatibility
        Method bestMatch = findBestMatchingMethod(candidates, actualParamTypes);
        
        if (bestMatch != null) {
            logger.debug("Found best matching method: {} with parameter types: {}", 
                        bestMatch.getName(), 
                        java.util.Arrays.toString(bestMatch.getParameterTypes()));
            return bestMatch;
        }
        
        // Fallback: return the first candidate if no perfect match found
        logger.warn("Could not find perfect method match, using first candidate");
        return candidates.get(0);
    }

    /**
     * Infers the actual types of input parameters by parsing string representations.
     * This helps distinguish between double[], double[][], double[][][], etc.
     * Dynamically supports arrays of any dimension.
     *
     * @param inputDataArray The raw input data (may contain strings)
     * @return Array of inferred parameter types
     */
    private Class<?>[] inferParameterTypes(Object[] inputDataArray) {
        Class<?>[] types = new Class<?>[inputDataArray.length];
        
        for (int i = 0; i < inputDataArray.length; i++) {
            Object value = inputDataArray[i];
            
            if (value instanceof String) {
                String strValue = ((String) value).trim();
                
                // Check if it's an array representation
                if (strValue.startsWith("[") && strValue.endsWith("]")) {
                    // Determine array dimension dynamically
                    int dimensions = countArrayDimensions(strValue);
                    
                    // Build the array type dynamically based on dimension count
                    types[i] = buildArrayType(double.class, dimensions);
                } else {
                    // Non-array string - try to infer basic type
                    types[i] = inferBasicType(strValue);
                }
            } else if (value != null) {
                // Already a concrete object
                types[i] = value.getClass();
            } else {
                types[i] = Object.class;
            }
        }
        
        return types;
    }

    /**
     * Builds an array type dynamically based on the base type and number of dimensions.
     * E.g., buildArrayType(double.class, 1) -> double[].class
     *       buildArrayType(double.class, 2) -> double[][].class
     *       buildArrayType(double.class, 3) -> double[][][].class
     *
     * @param baseType   The base component type (e.g., double.class)
     * @param dimensions The number of array dimensions
     * @return The array class type
     */
    private Class<?> buildArrayType(Class<?> baseType, int dimensions) {
        if (dimensions <= 0) {
            return baseType;
        }
        
        // Start with the base type
        Class<?> arrayType = baseType;
        
        // Wrap it in array dimensions
        for (int i = 0; i < dimensions; i++) {
            arrayType = java.lang.reflect.Array.newInstance(arrayType, 0).getClass();
        }
        
        return arrayType;
    }

    /**
     * Counts the number of dimensions in an array string representation.
     * E.g., "[1,2]" -> 1, "[[1,2],[3,4]]" -> 2, "[[[1,2]]]" -> 3
     *
     * @param arrayStr The string representation of an array
     * @return Number of dimensions
     */
    private int countArrayDimensions(String arrayStr) {
        if (arrayStr == null || !arrayStr.startsWith("[")) {
            return 0;
        }
        
        int dimensions = 0;
        int i = 0;
        while (i < arrayStr.length() && arrayStr.charAt(i) == '[') {
            dimensions++;
            i++;
        }
        
        return dimensions;
    }

    /**
     * Infers the basic type from a non-array string value.
     *
     * @param strValue The string value
     * @return The inferred Java type
     */
    private Class<?> inferBasicType(String strValue) {
        if (strValue.equalsIgnoreCase("true") || strValue.equalsIgnoreCase("false")) {
            return boolean.class;
        }
        
        try {
            Integer.parseInt(strValue);
            return int.class;
        } catch (NumberFormatException e) {
            // Not an int
        }
        
        try {
            Long.parseLong(strValue);
            return long.class;
        } catch (NumberFormatException e) {
            // Not a long
        }
        
        try {
            Double.parseDouble(strValue);
            return double.class;
        } catch (NumberFormatException e) {
            // Not a double
        }
        
        // Default to String
        return String.class;
    }

    /**
     * Finds the best matching method based on parameter type compatibility.
     * Uses a scoring system to rank candidates.
     *
     * @param candidates       List of candidate methods
     * @param actualParamTypes The actual types of input parameters
     * @return The best matching method, or null if no good match
     */
    private Method findBestMatchingMethod(java.util.List<Method> candidates, Class<?>[] actualParamTypes) {
        Method bestMethod = null;
        int bestScore = -1;
        
        for (Method method : candidates) {
            Class<?>[] methodParamTypes = method.getParameterTypes();
            int score = calculateTypeCompatibilityScore(methodParamTypes, actualParamTypes);
            
            if (score > bestScore) {
                bestScore = score;
                bestMethod = method;
            }
        }
        
        // Only return if we have a reasonable match (score > 0)
        return bestScore > 0 ? bestMethod : null;
    }

    /**
     * Calculates a compatibility score between method parameter types and actual parameter types.
     * Higher score means better match.
     *
     * @param methodParamTypes The parameter types declared in the method
     * @param actualParamTypes The actual types of the input data
     * @return Compatibility score (higher is better)
     */
    private int calculateTypeCompatibilityScore(Class<?>[] methodParamTypes, Class<?>[] actualParamTypes) {
        if (methodParamTypes.length != actualParamTypes.length) {
            return -1; // Parameter count mismatch
        }
        
        int totalScore = 0;
        
        for (int i = 0; i < methodParamTypes.length; i++) {
            Class<?> methodType = methodParamTypes[i];
            Class<?> actualType = actualParamTypes[i];
            
            int paramScore = calculateSingleParamScore(methodType, actualType);
            
            if (paramScore < 0) {
                return -1; // Incompatible parameter
            }
            
            totalScore += paramScore;
        }
        
        return totalScore;
    }

    /**
     * Calculates compatibility score for a single parameter.
     *
     * @param methodType  The type expected by the method
     * @param actualType  The actual type of the input
     * @return Score (higher = better match), -1 if incompatible
     */
    private int calculateSingleParamScore(Class<?> methodType, Class<?> actualType) {
        // Exact match gets highest score
        if (methodType == actualType) {
            return 100;
        }
        
        // Handle numeric type promotions
        if (isNumericType(actualType) && isNumericType(methodType)) {
            // Prefer exact type match, but allow safe promotions
            if (canPromote(actualType, methodType)) {
                return 50; // Safe promotion (e.g., int -> double)
            }
        }
        
        // Handle array dimension matching
        if (isArrayType(actualType) && isArrayType(methodType)) {
            int actualDims = getArrayDimensions(actualType);
            int methodDims = getArrayDimensions(methodType);
            
            if (actualDims == methodDims) {
                // Same dimension - check base type compatibility
                Class<?> actualBaseType = getArrayBaseType(actualType);
                Class<?> methodBaseType = getArrayBaseType(methodType);
                
                if (actualBaseType == methodBaseType) {
                    return 90; // Same dimension and base type
                } else if (isNumericType(actualBaseType) && isNumericType(methodBaseType)) {
                    return 40; // Same dimension, compatible numeric types
                }
            }
        }
        
        // Check if actual type can be assigned to method type (inheritance/interface)
        if (methodType.isAssignableFrom(actualType)) {
            return 30;
        }
        
        // Incompatible
        return -1;
    }

    /**
     * Checks if a type is numeric (int, long, float, double, etc.)
     */
    private boolean isNumericType(Class<?> type) {
        return type == int.class || type == Integer.class ||
               type == long.class || type == Long.class ||
               type == float.class || type == Float.class ||
               type == double.class || type == Double.class ||
               type == short.class || type == Short.class ||
               type == byte.class || type == Byte.class;
    }

    /**
     * Checks if one numeric type can be safely promoted to another.
     */
    private boolean canPromote(Class<?> from, Class<?> to) {
        // Define promotion rules (smaller type -> larger type)
        if (to == double.class || to == Double.class) {
            return isNumericType(from); // Everything can promote to double
        }
        if (to == float.class || to == Float.class) {
            return from == int.class || from == Integer.class ||
                   from == long.class || from == Long.class ||
                   from == short.class || from == Short.class ||
                   from == byte.class || from == Byte.class;
        }
        if (to == long.class || to == Long.class) {
            return from == int.class || from == Integer.class ||
                   from == short.class || from == Short.class ||
                   from == byte.class || from == Byte.class;
        }
        if (to == int.class || to == Integer.class) {
            return from == short.class || from == Short.class ||
                   from == byte.class || from == Byte.class;
        }
        return false;
    }

    /**
     * Checks if a type is an array type.
     */
    private boolean isArrayType(Class<?> type) {
        return type.isArray();
    }

    /**
     * Gets the number of dimensions of an array type.
     * E.g., double[] -> 1, double[][] -> 2, double[][][] -> 3
     */
    private int getArrayDimensions(Class<?> arrayType) {
        if (!arrayType.isArray()) {
            return 0;
        }
        
        int dimensions = 0;
        Class<?> current = arrayType;
        while (current.isArray()) {
            dimensions++;
            current = current.getComponentType();
        }
        return dimensions;
    }

    /**
     * Gets the base component type of an array.
     * E.g., double[][] -> double.class, int[] -> int.class
     */
    private Class<?> getArrayBaseType(Class<?> arrayType) {
        if (!arrayType.isArray()) {
            return arrayType;
        }
        
        Class<?> current = arrayType;
        while (current.isArray()) {
            current = current.getComponentType();
        }
        return current;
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
        modelCache.clear();
        logger.info("Model cache cleared");
    }

    /**
     * Returns the number of cached models.
     */
    public static int getCachedModelCount() {
        return modelCache.size();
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
