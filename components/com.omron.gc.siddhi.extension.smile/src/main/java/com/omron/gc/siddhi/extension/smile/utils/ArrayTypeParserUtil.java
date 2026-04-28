package com.omron.gc.siddhi.extension.smile.utils;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Utility class for parsing and converting array types.
 * Provides methods to parse string representations of arrays (1D, 2D, ND) 
 * and convert them to appropriate Java array types.
 */
public class ArrayTypeParserUtil {
    
    private static final Logger logger = LoggerFactory.getLogger(ArrayTypeParserUtil.class);
    private static final Gson gson = new Gson();
    
    /**
     * Parses a string representation to an array of the specified target type using Gson.
     * Supports automatic type conversion for various array types.
     *
     * @param arrayStr   The string representation (e.g., "[1.0, 2.0, 3.0]" or "[[1.0, 2.0], [3.0, 4.0]]")
     * @param targetType The target array type (e.g., double[].class, int[][].class)
     * @return Parsed and type-converted array
     */
    public static Object parseStringToArray(String arrayStr, Class<?> targetType) {
        try {
            // Use Gson to parse and convert in one step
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
     * Manual fallback parsing method for edge cases.
     * Supports arrays of any dimension by recursively parsing.
     */
    private static Object parseStringToArrayManual(String arrayStr, Class<?> targetType) {
        try {
            if (!targetType.isArray()) {
                return convertBasicType(arrayStr, targetType);
            }
            
            int dimensions = countArrayDimensions(arrayStr);
            Class<?> baseType = TypeSystemUtil.getBaseComponentType(targetType);
            
            if (dimensions == 1) {
                return parseOneDimensionalArray(arrayStr, baseType);
            } else if (dimensions == 2) {
                return parseTwoDimensionalArray(arrayStr, baseType);
            } else if (dimensions >= 3) {
                return parseMultiDimensionalArray(arrayStr, baseType, dimensions);
            }
            
            return parseDoubleArray(arrayStr);
        } catch (Exception e) {
            logger.error("Manual parsing failed: {}", e.getMessage(), e);
            throw new IllegalArgumentException("Failed to manually parse array: " + arrayStr, e);
        }
    }
    
    /**
     * Parses a one-dimensional array string.
     */
    private static Object parseOneDimensionalArray(String arrayStr, Class<?> baseType) {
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
    private static Object parseTwoDimensionalArray(String arrayStr, Class<?> baseType) {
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
     * Parses multi-dimensional arrays (3D and higher).
     */
    private static Object parseMultiDimensionalArray(String arrayStr, Class<?> baseType, int dimensions) {
        logger.warn("Manual parsing of {}D arrays is limited. Consider using Gson or simplifying input.", dimensions);
        return parseDoubleNDimensionalArray(arrayStr, dimensions);
    }
    
    /**
     * Generic N-dimensional array parser using Gson for reliability.
     */
    private static Object parseDoubleNDimensionalArray(String arrayStr, int dimensions) {
        try {
            Class<?> arrayType = buildArrayType(double.class, dimensions);
            return gson.fromJson(arrayStr, arrayType);
        } catch (Exception e) {
            logger.error("Even Gson failed for {}D array: {}", dimensions, e.getMessage());
            throw new IllegalArgumentException("Cannot parse " + dimensions + "D array: " + arrayStr, e);
        }
    }
    
    /**
     * Builds an array type dynamically based on the base type and number of dimensions.
     * E.g., buildArrayType(double.class, 1) -> double[].class
     *       buildArrayType(double.class, 2) -> double[][].class
     *
     * @param baseType   The base component type
     * @param dimensions The number of array dimensions
     * @return The array class type
     */
    public static Class<?> buildArrayType(Class<?> baseType, int dimensions) {
        if (dimensions <= 0) {
            return baseType;
        }
        
        Class<?> arrayType = baseType;
        for (int i = 0; i < dimensions; i++) {
            arrayType = java.lang.reflect.Array.newInstance(arrayType, 0).getClass();
        }
        
        return arrayType;
    }
    
    /**
     * Counts the number of dimensions in an array string representation.
     * E.g., "[1,2]" -> 1, "[[1,2],[3,4]]" -> 2, "[[[1,2]]]" -> 3
     */
    public static int countArrayDimensions(String arrayStr) {
        if (arrayStr == null || !arrayStr.startsWith("[")) {
            return 0;
        }
        
        int dimensions = 0;
        for (char c : arrayStr.toCharArray()) {
                if (c == '[') {
                    dimensions++;
                }else{
                    break;
                }
        }
        
        return dimensions;
    }
    
    /**
     * Parses and converts a value to the target type.
     * Handles string-to-array conversion with proper type casting.
     */
    public static Object parseAndConvertValue(Object value, Class<?> targetType) {
        if (value == null) {
            return null;
        }
        
        if (targetType.isInstance(value)) {
            return value;
        }
        
        if (value instanceof String) {
            String strValue = ((String) value).trim();
            
            if (strValue.startsWith("[") && strValue.endsWith("]")) {
                try {
                    return parseStringToArray(strValue, targetType);
                } catch (Exception e) {
                    logger.warn("Failed to parse string '{}' to target type {}: {}", 
                               strValue, targetType.getSimpleName(), e.getMessage());
                    return value;
                }
            }
            
            return convertBasicType(strValue, targetType);
        }
        
        return convertToTargetType(value, targetType);
    }
    
    /**
     * Converts basic types from string using Gson.
     */
    private static Object convertBasicType(String strValue, Class<?> targetType) {
        try {
            return gson.fromJson(strValue, targetType);
        } catch (Exception e) {
            logger.warn("Gson conversion failed for '{}' to {}: {}. Using manual conversion.", 
                       strValue, targetType.getSimpleName(), e.getMessage());
            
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
     * Converts a value to the target type (for non-string values).
     */
    private static Object convertToTargetType(Object value, Class<?> targetType) {
        if (value == null || targetType.isInstance(value)) {
            return value;
        }
        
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
    
    // ===== Helper methods for manual array parsing =====
    
    private static double[] parseDoubleArray(String arrayStr) {
        String content = arrayStr.substring(1, arrayStr.length() - 1).trim();
        
        if (content.isEmpty()) {
            return new double[0];
        }
        
        String[] parts = content.split(",");
        double[] result = new double[parts.length];
        
        for (int i = 0; i < parts.length; i++) {
            result[i] = Double.parseDouble(parts[i].trim());
        }
        
        return result;
    }
    
    private static double[][] parseDouble2DArray(String arrayStr) {
        String content = arrayStr.trim();
        if (content.startsWith("[")) {
            content = content.substring(1);
        }
        if (content.endsWith("]")) {
            content = content.substring(0, content.length() - 1);
        }
        content = content.trim();
        
        java.util.List<double[]> rows = new java.util.ArrayList<>();
        int depth = 0;
        int start = 0;
        
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    String rowStr = content.substring(start, i + 1);
                    rows.add(parseDoubleArray(rowStr));
                    start = i + 1;
                    if (i + 1 < content.length() && content.charAt(i + 1) == ',') {
                        start = i + 2;
                        i++;
                    }
                }
            }
        }
        
        double[][] result = new double[rows.size()][];
        for (int i = 0; i < rows.size(); i++) {
            result[i] = rows.get(i);
        }
        
        return result;
    }
    
    private static float[] convertToFloatArray(double[] doubleArray) {
        float[] result = new float[doubleArray.length];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = (float) doubleArray[i];
        }
        return result;
    }
    
    private static int[] convertToIntArray(double[] doubleArray) {
        int[] result = new int[doubleArray.length];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = (int) doubleArray[i];
        }
        return result;
    }
    
    private static long[] convertToLongArray(double[] doubleArray) {
        long[] result = new long[doubleArray.length];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = (long) doubleArray[i];
        }
        return result;
    }
    
    private static float[][] convertToFloat2DArray(double[][] doubleArray) {
        float[][] result = new float[doubleArray.length][];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = convertToFloatArray(doubleArray[i]);
        }
        return result;
    }
    
    private static int[][] convertToInt2DArray(double[][] doubleArray) {
        int[][] result = new int[doubleArray.length][];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = convertToIntArray(doubleArray[i]);
        }
        return result;
    }
    
    private static long[][] convertToLong2DArray(double[][] doubleArray) {
        long[][] result = new long[doubleArray.length][];
        for (int i = 0; i < doubleArray.length; i++) {
            result[i] = convertToLongArray(doubleArray[i]);
        }
        return result;
    }
    
    private static boolean[] parseBooleanArray(String arrayStr) {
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
    
    private static String[] parseStringArray(String arrayStr) {
        String content = arrayStr.substring(1, arrayStr.length() - 1).trim();
        if (content.isEmpty()) {
            return new String[0];
        }
        
        String[] parts = content.split(",");
        String[] result = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].trim();
            if (part.startsWith("\"") && part.endsWith("\"")) {
                part = part.substring(1, part.length() - 1);
            } else if (part.startsWith("'") && part.endsWith("'")) {
                part = part.substring(1, part.length() - 1);
            }
            result[i] = part;
        }
        return result;
    }
}
