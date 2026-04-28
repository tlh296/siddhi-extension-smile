package com.omron.gc.siddhi.extension.smile.utils;

/**
 * Utility class for Java type system operations.
 * Provides methods for type checking, compatibility assessment, and array type manipulation.
 */
public class TypeSystemUtil {
    
    /**
     * Checks if a type is numeric (int, long, float, double, etc.)
     */
    public static boolean isNumericType(Class<?> type) {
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
    public static boolean canPromote(Class<?> from, Class<?> to) {
        if (to == double.class || to == Double.class) {
            return isNumericType(from);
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
     * Gets the number of dimensions of an array type.
     * E.g., double[] -> 1, double[][] -> 2, double[][][] -> 3
     */
    public static int getArrayDimensions(Class<?> arrayType) {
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
    public static Class<?> getArrayBaseType(Class<?> arrayType) {
        if (!arrayType.isArray()) {
            return arrayType;
        }
        
        Class<?> current = arrayType;
        while (current.isArray()) {
            current = current.getComponentType();
        }
        return current;
    }
    
    /**
     * Gets the base component type of an array type (alias for getArrayBaseType).
     * E.g., double[][][] -> double.class
     */
    public static Class<?> getBaseComponentType(Class<?> arrayType) {
        return getArrayBaseType(arrayType);
    }
    
    /**
     * Checks if a type is an array type.
     */
    public static boolean isArrayType(Class<?> type) {
        return type != null && type.isArray();
    }


    
    /**
     * Parses a base type (non-array) to Class object.
     */
    public static Class<?> parseBaseType(String typeName) throws ClassNotFoundException {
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
}
