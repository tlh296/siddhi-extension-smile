package com.omron.gc.siddhi.extension.smile.utils;

import io.siddhi.core.exception.SiddhiAppRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Utility class for intelligent method matching and overload resolution.
 * Provides methods to find the best matching method based on parameter types,
 * calculate type compatibility scores, and handle varargs.
 */
public class MethodMatcherUtil {
    
    private static final Logger logger = LoggerFactory.getLogger(MethodMatcherUtil.class);
    
    /**
     * Finds the best matching method from candidates based on parameter type compatibility.
     * Uses a scoring system to rank candidates.
     *
     * @param clazz          The class to search for methods
     * @param methodName     The method name
     * @param paramCount     Expected parameter count
     * @param actualParamTypes The actual types of input parameters (can be null for inference)
     * @return The best matching method, or null if not found
     */
    public static Method findBestMatchingMethod(Class<?> clazz, String methodName, 
                                                int paramCount, Class<?>[] actualParamTypes) {
        // Get all methods with the given name and matching parameter count
        List<Method> candidates = new ArrayList<>();
        
        for (Method method : clazz.getMethods()) {
            if (method.getName().equals(methodName)) {
                // For non-varargs methods, check exact parameter count
                if (!method.isVarArgs() && method.getParameterCount() == paramCount) {
                    candidates.add(method);
                }
                // For varargs methods, check minimum parameter count
                else if (method.isVarArgs() && method.getParameterCount() <= paramCount + 1) {
                    candidates.add(method);
                }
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
        if (actualParamTypes != null && actualParamTypes.length > 0) {
            Method bestMatch = findBestMatchingMethod(candidates, actualParamTypes);
            
            if (bestMatch != null) {
                logger.debug("Found best matching method: {} with parameter types: {}", 
                            bestMatch.getName(), 
                            Arrays.toString(bestMatch.getParameterTypes()));
                return bestMatch;
            }
        }
        
        // Fallback: prefer simplest method (fewest params) or first candidate
        candidates.sort((m1, m2) -> Integer.compare(m1.getParameterCount(), m2.getParameterCount()));
        return candidates.get(0);
    }
    
    /**
     * Finds the best matching method from a list of candidates.
     *
     * @param candidates       List of candidate methods
     * @param actualParamTypes The actual types of input parameters
     * @return The best matching method, or null if no good match
     */
    public static Method findBestMatchingMethod(List<Method> candidates, Class<?>[] actualParamTypes) {
        Method bestMethod = null;
        int bestScore = -1;
        
        for (Method method : candidates) {
            Class<?>[] methodParamTypes = method.getParameterTypes();
            int score = calculateCompatibilityScore(method, actualParamTypes);
            
            if (score > bestScore) {
                bestScore = score;
                bestMethod = method;
            }
        }
        
        // Only return if we have a reasonable match (score > 0)
        return bestScore > 0 ? bestMethod : null;
    }
    
    /**
     * Calculates compatibility score between method parameters and expected types.
     * Higher score = better match. Returns -1 if incompatible.
     */
    public static int calculateCompatibilityScore(Method method, Class<?>[] expectedTypes) {
        Class<?>[] paramTypes = method.getParameterTypes();
        
        // Handle varargs
        if (method.isVarArgs()) {
            int fixedParams = paramTypes.length - 1;
            if (expectedTypes.length < fixedParams) {
                return -1;
            }
            
            int score = 0;
            for (int i = 0; i < fixedParams; i++) {
                int paramScore = calculateTypeCompatibility(paramTypes[i], expectedTypes[i]);
                if (paramScore == -1) {
                    return -1;
                }
                score += paramScore;
            }
            
            return score + 10; // Bonus for varargs flexibility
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
     * 100 = exact match, 90 = autoboxing, 80 = inheritance, 50 = safe promotion, -1 = incompatible
     */
    public static int calculateTypeCompatibility(Class<?> expected, Class<?> actual) {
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
        
        // Array dimension matching
        if (TypeSystemUtil.isArrayType(actual) && TypeSystemUtil.isArrayType(expected)) {
            int actualDims = TypeSystemUtil.getArrayDimensions(actual);
            int methodDims = TypeSystemUtil.getArrayDimensions(expected);
            
            if (actualDims == methodDims) {
                Class<?> actualBaseType = TypeSystemUtil.getArrayBaseType(actual);
                Class<?> methodBaseType = TypeSystemUtil.getArrayBaseType(expected);
                
                if (actualBaseType == methodBaseType) {
                    return 90; // Same dimension and base type
                } else if (TypeSystemUtil.isNumericType(actualBaseType) && 
                          TypeSystemUtil.isNumericType(methodBaseType)) {
                    return 40; // Same dimension, compatible numeric types
                }
            }
        }
        
        // Numeric type promotions
        if (TypeSystemUtil.isNumericType(actual) && TypeSystemUtil.isNumericType(expected)) {
            if (TypeSystemUtil.canPromote(actual, expected)) {
                return 50;
            }
        }
        
        return -1; // Incompatible
    }
    
    /**
     * Infers the actual types of input parameters by parsing string representations.
     * This helps distinguish between double[], double[][], double[][][], etc.
     *
     * @param inputDataArray The raw input data (may contain strings)
     * @return Array of inferred parameter types
     */
    public static Class<?>[] inferParameterTypes(Object[] inputDataArray) {
        Class<?>[] types = new Class<?>[inputDataArray.length];
        
        for (int i = 0; i < inputDataArray.length; i++) {
            Object value = inputDataArray[i];
            
            if (value instanceof String) {
                String strValue = ((String) value).trim();
                
                if (strValue.startsWith("[") && strValue.endsWith("]")) {
                    int dimensions = ArrayTypeParserUtil.countArrayDimensions(strValue);
                    types[i] = ArrayTypeParserUtil.buildArrayType(double.class, dimensions);
                } else {
                    types[i] = inferBasicType(strValue);
                }
            } else if (value != null) {
                types[i] = value.getClass();
            } else {
                types[i] = Object.class;
            }
        }
        
        return types;
    }
    
    /**
     * Infers the basic type from a non-array string value.
     */
    private static Class<?> inferBasicType(String strValue) {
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
        
        return String.class;
    }
    
    /**
     * Handles varargs by padding missing arguments with appropriate empty arrays.
     */
    public static Object[] handleVarargs(Method method, Object[] providedArgs) {
        if (!method.isVarArgs()) {
            return providedArgs;
        }
        
        Class<?>[] paramTypes = method.getParameterTypes();
        int fixedParamCount = paramTypes.length - 1;
        
        if (providedArgs.length < fixedParamCount) {
            throw new SiddhiAppRuntimeException(
                "params not enough: need " + fixedParamCount + " , receive " + providedArgs.length + " 个");
        }
        
        if (providedArgs.length >= paramTypes.length) {
            return providedArgs;
        } else {
            Object[] finalArgs = new Object[paramTypes.length];
            System.arraycopy(providedArgs, 0, finalArgs, 0, fixedParamCount);
            
            // Varargs parameter → assign empty array (not null!)
            Class<?> varArgType = paramTypes[fixedParamCount].getComponentType();
            finalArgs[fixedParamCount] = java.lang.reflect.Array.newInstance(varArgType, 0);
            
            logger.debug("自动补齐可变参数：固定参数{}个，传入{}个 → 补齐为空数组", 
                        fixedParamCount, providedArgs.length);
            return finalArgs;
        }
    }
}
