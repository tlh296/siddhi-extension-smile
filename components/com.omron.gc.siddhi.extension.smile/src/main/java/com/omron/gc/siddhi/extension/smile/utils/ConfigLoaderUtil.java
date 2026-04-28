package com.omron.gc.siddhi.extension.smile.utils;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.ObjectInputStream;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Utility class for loading JSON configuration files and model files.
 * Supports multiple loading strategies: absolute path, Karaf relative path, and classpath resource.
 * 
 * Configuration via system properties:
 * - siddhi.smile.json.path: Custom JSON config directory (default: resources/jsons/)
 * - siddhi.smile.model.path: Custom model directory (default: resources/models/)
 */
public class ConfigLoaderUtil {
    
    private static final Logger logger = LoggerFactory.getLogger(ConfigLoaderUtil.class);
    private static final Gson gson = new Gson();
    
    // System property names for custom paths
    private static final String JSON_PATH_PROPERTY = "siddhi.smile.json.path";
    private static final String MODEL_PATH_PROPERTY = "siddhi.smile.model.path";
    
    // Default paths
    private static final String DEFAULT_JSON_PATH = "resources/jsons/";
    private static final String DEFAULT_MODEL_PATH = "resources/models/";
    
    // Cache for loaded models to avoid repeated file I/O
    private static final ConcurrentHashMap<String, Object> modelCache = new ConcurrentHashMap<>();
    
    /**
     * Gets the JSON config directory path.
     * Priority: system property > default value
     * 
     * @return The JSON config directory path
     */
    private static String getJsonPath() {
        String customPath = System.getProperty(JSON_PATH_PROPERTY);
        if (customPath != null && !customPath.isEmpty()) {
            logger.debug("Using custom JSON path from system property: {}", customPath);
            return ensureTrailingSlash(customPath);
        }
        return DEFAULT_JSON_PATH;
    }
    
    /**
     * Gets the model directory path.
     * Priority: system property > default value
     * 
     * @return The model directory path
     */
    private static String getModelPath() {
        String customPath = System.getProperty(MODEL_PATH_PROPERTY);
        if (customPath != null && !customPath.isEmpty()) {
            logger.debug("Using custom model path from system property: {}", customPath);
            return ensureTrailingSlash(customPath);
        }
        return DEFAULT_MODEL_PATH;
    }
    
    /**
     * Ensures the path ends with a slash.
     * 
     * @param path The path to normalize
     * @return Normalized path with trailing slash
     */
    private static String ensureTrailingSlash(String path) {
        if (path == null || path.isEmpty()) {
            return path;
        }
        return path.endsWith("/") ? path : path + "/";
    }
    
    /**
     * Resolves a file path using multiple strategies.
     * Search order:
     * 1. Absolute path (if provided)
     * 2. Karaf home directory with configurable sub-path: $KARAF_HOME/{subPath}/{path}
     *    - For JSON configs: uses siddhi.smile.json.path system property or default resources/jsons/
     *    - For models: uses siddhi.smile.model.path system property or default resources/models/
     * 3. Classpath resource
     * 
     * @param filePath The file path or resource name to resolve
     * @param subPath The sub-path under Karaf home (can be configured via system properties)
     * @return Resolved File object, or null if not found
     */
    public static File resolveFilePath(String path, String filePath) {
        if (filePath == null || filePath.isEmpty()) {
            return null;
        }
        
        File file = new File(filePath);
        
        // If absolute path, return directly
        if (file.isAbsolute() && file.exists()) {
            logger.debug("Using absolute path: {}", file.getAbsolutePath());
            return file;
        }
        
        // Try Karaf home directory with configurable sub-path
        String karafHome = System.getProperty("karaf.home");
        if (karafHome != null && !karafHome.isEmpty()) {
            // Use the provided subPath parameter (which may come from system property configuration)
            String actualPath = path != null ? path : "";
            File karafFile = new File(karafHome, actualPath + filePath);
            if (karafFile.exists()) {
                logger.debug("Found file in Karaf {}: {}", actualPath, karafFile.getAbsolutePath());
                return karafFile;
            }
        }
        
        // Try classpath resource
        java.io.InputStream is = ConfigLoaderUtil.class.getClassLoader().getResourceAsStream(filePath);
        if (is != null) {
            try {
                // For classpath resources, we need to read the content differently
                // Return a special marker or handle in the calling method
                logger.debug("Found resource in classpath: {}", filePath);
                return null; // Will be handled specially by caller
            } finally {
                try {
                    is.close();
                } catch (Exception e) {
                    logger.warn("Error closing input stream: {}", e.getMessage());
                }
            }
        }
        
        // Not found
        logger.debug("File not found: {} (tried absolute, Karaf, and classpath)", filePath);
        return null;
    }
    
    /**
     * Loads JSON configuration from file or resource.
     * Supports both absolute and relative paths.
     * For relative paths in Karaf environment, looks in configurable directory:
     * - Uses system property 'siddhi.smile.json.path' if set (e.g., etc/configs/)
     * - Falls back to default: KARAF_HOME/resources/jsons/
     * Also tries classpath resource as final fallback.
     * 
     * @param configPath The configuration file path or resource name
     * @return Parsed JsonObject
     * @throws RuntimeException if configuration cannot be loaded
     */
    public static JsonObject loadConfigJson(String configPath) {
        try {
            // Get the configured JSON path (from system property or default)
            String jsonPath = getJsonPath();
            
            // First try to resolve as a file
            
            File configFile = resolveFilePath(jsonPath, configPath);
            if (configFile != null && configFile.exists()) {
                // Load from file system
                java.nio.file.Path path = configFile.toPath();
                String jsonStr = new String(java.nio.file.Files.readAllBytes(path), "UTF-8");
                return gson.fromJson(jsonStr, JsonObject.class);
            }
            
            // Try classpath resource
            java.io.InputStream is = ConfigLoaderUtil.class.getClassLoader().getResourceAsStream(configPath);
            if (is != null) {
                try {
                    java.util.Scanner scanner = new java.util.Scanner(is, "UTF-8");
                    String jsonStr = scanner.useDelimiter("\\A").next();
                    scanner.close();
                    return gson.fromJson(jsonStr, JsonObject.class);
                } finally {
                    try {
                        is.close();
                    } catch (Exception e) {
                        logger.warn("Error closing input stream: {}", e.getMessage());
                    }
                }
            }
            
            throw new RuntimeException("Configuration file not found: " + configPath + 
                                     " (tried: absolute path, Karaf etc/jsons/, and classpath)");
            
        } catch (Exception e) {
            throw new RuntimeException("Failed to load config: " + configPath, e);
        }
    }

    /**
     * Loads model from file path if needed, otherwise returns the model object directly.
     * Uses caching to avoid repeated file I/O for the same model path.
     * 
     * For file paths in Karaf environment:
     * - Uses system property 'siddhi.smile.model.path' if set (e.g., etc/models/)
     * - Falls back to default: KARAF_HOME/resources/models/
     *
     * @param modelOrPath Either a model object or a file path string
     * @return The loaded model object
     * @throws Exception if model loading fails
     */
    public static Object loadModelIfNeeded(Object modelOrPath) throws Exception {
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

        // Get the configured model path (from system property or default)
        String modelDirPath = getModelPath();
        
        // Resolve file path
        File modelFile = resolveFilePath(modelDirPath, modelPath);
        if (modelFile == null || !modelFile.exists()) {
            throw new IllegalArgumentException("Model file not found: " + modelPath + 
                                             " (tried: absolute path, Karaf " + modelDirPath + ", and classpath)");
        }
        
        // Load model from file
        logger.info("Loading model from file: {}", modelFile.getAbsolutePath());
        Object model = loadModelFromFile(modelFile);
        
        // Cache the loaded model
        if (model != null) {
            modelCache.put(modelPath, model);
            logger.info("Model loaded and cached successfully from: {}", modelFile.getAbsolutePath());
        }
        
        return model;
    }

    /**
     * Loads a serialized model from a file.
     *
     * @param modelFile The model file to load
     * @return The deserialized model object
     * @throws Exception if loading fails
     */
    private static Object loadModelFromFile(File modelFile) throws Exception {
        if (!modelFile.canRead()) {
            throw new IllegalArgumentException("Cannot read model file: " + modelFile.getAbsolutePath());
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
}
