package com.omron.gc.siddhi.extension.smile;

import io.siddhi.annotation.Example;
import io.siddhi.annotation.Extension;
import io.siddhi.annotation.Parameter;
import io.siddhi.annotation.ParameterOverload;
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

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Extracts specified fields from a Java object result.
 * This extension allows you to extract one or more fields from custom objects
 * (like PCA results) and output them as separate attributes in the stream.
 */
@Extension(
        name = "fieldExtractor",
        namespace = "smile",
        description = "Extracts specified fields from a Java object and outputs them as stream attributes. " +
                "Supports nested field access using dot notation (e.g., 'object.field.subField').",
        parameters = {
                @Parameter(name = "source.object",
                        description = "The input field containing the Java object from which to extract fields.",
                        type = {DataType.OBJECT},
                        dynamic = true,
                        optional = false),
                @Parameter(name = "field.name",
                        description = "One or more field names to extract from the object. " +
                                "Use dot notation for nested fields (e.g., 'variance', 'center', 'loadings').",
                        type = {DataType.STRING},
                        dynamic = false,
                        optional = false)
        },
        parameterOverloads = {
                @ParameterOverload(parameterNames = {"source.object", "field.name","..."}),
        },
        returnAttributes = {},
        examples = {
                @Example(
                        syntax = "define stream InputStream (pcaResult object);\n" +
                                "@info(name = 'extract-fields')\n" +
                                "from InputStream#smile:fieldExtractor(pcaResult, 'variance', 'center', 'loadings')\n" +
                                "select variance, center, loadings\n" +
                                "insert into OutputStream;",
                        description = "Extracts 'variance', 'center', and 'loadings' fields from the PCA result object."
                ),
                @Example(
                        syntax = "define stream InputStream (result object);\n" +
                                "@info(name = 'extract-nested')\n" +
                                "from InputStream#smile:fieldExtractor(result, 'model.variance', 'model.center')\n" +
                                "select model_variance, model_center\n" +
                                "insert into OutputStream;",
                        description = "Extracts nested fields using dot notation."
                )
        }
)
public class FieldExtractorStreamProcessorExtension extends StreamProcessor<FieldExtractorStreamProcessorExtension.ExtensionState> {

    private static final Logger logger = LoggerFactory.getLogger(FieldExtractorStreamProcessorExtension.class);

    private List<Attribute> returnAttributes;
    private String[] fieldNames;

    @Override
    public void start() {
        // No initialization required
    }

    @Override
    public void stop() {
        // No cleanup required
    }

    @Override
    protected void process(ComplexEventChunk<StreamEvent> complexEventChunk, Processor processor,
                          StreamEventCloner streamEventCloner, ComplexEventPopulater complexEventPopulater,
                          ExtensionState extensionState) {

        
        List<ComplexEventChunk<StreamEvent>> streamEventChunks = new ArrayList<>();

        synchronized (this) { 
            ComplexEventChunk<StreamEvent> outputStreamEventChunk = new ComplexEventChunk<>();
            while (complexEventChunk.hasNext()) {
                StreamEvent streamEvent = complexEventChunk.next();

                try {
                    // Get the source object from the first expression executor
                    Object sourceObject = extensionState.sourceObjectExecutor.execute(streamEvent);

                    if (sourceObject == null) {
                        logger.warn("Source object is null, skipping field extraction");
                        continue;
                    }

                    // Extract all specified fields
                    Object[] extractedValues = new Object[fieldNames.length];
                    for (int i = 0; i < fieldNames.length; i++) {
                        extractedValues[i] = extractFieldValue(sourceObject, fieldNames[i]);
                    }

                    // Create output event with extracted values
                    StreamEvent outputStreamEvent = streamEventCloner.copyStreamEvent(streamEvent);
                    complexEventPopulater.populateComplexEvent(outputStreamEvent, extractedValues);

                    // Send to next processor
                    complexEventChunk.remove();
                    outputStreamEventChunk.add(outputStreamEvent);
                    streamEventChunks.add(outputStreamEventChunk);

                } catch (Exception e) {
                    logger.error("Error extracting fields from object: {}", e.getMessage(), e);
                    throw new RuntimeException("Failed to extract fields: " + e.getMessage(), e);
                }
            }

            // Pass the processed events to the next processor
            nextProcessor.process(outputStreamEventChunk);
        }
        
    }

    /**
     * Extracts a field value from an object using reflection.
     * Supports nested field access using dot notation.
     *
     * @param obj       The source object
     * @param fieldName The field name (supports dot notation for nested fields)
     * @return The extracted field value
     */
    private Object extractFieldValue(Object obj, String fieldName) throws Exception {
        if (obj == null) {
            return null;
        }

        // Handle nested fields (e.g., "model.variance")
        String[] parts = fieldName.split("\\.");
        Object currentObj = obj;

        for (String part : parts) {
            currentObj = getFieldValue(currentObj, part.trim());
            if (currentObj == null) {
                logger.warn("Field '{}' not found or returned null in object of type {}", 
                        part, currentObj != null ? currentObj.getClass().getName() : "null");
                return null;
            }
        }

        return currentObj;
    }

    /**
     * Gets a single field value from an object.
     * Tries getter method first, then direct field access.
     *
     * @param obj       The object
     * @param fieldName The field name
     * @return The field value
     */
    private Object getFieldValue(Object obj, String fieldName) throws Exception {
        Class<?> clazz = obj.getClass();

        // Try getter method first (e.g., getVariance(), isVariance())
        Method getterMethod = findGetterMethod(clazz, fieldName);
        if (getterMethod != null) {
            return getterMethod.invoke(obj);
        }

        // Try direct field access
        Field field = findField(clazz, fieldName);
        if (field != null) {
            field.setAccessible(true);
            return field.get(obj);
        }

        throw new NoSuchFieldException("Field '" + fieldName + "' not found in class " + clazz.getName());
    }

    /**
     * Finds a getter method for the given field name.
     *
     * @param clazz     The class to search
     * @param fieldName The field name
     * @return The getter method, or null if not found
     */
    private Method findGetterMethod(Class<?> clazz, String fieldName) {
        // Try standard getter: getFieldName()
        String getterName = "get" + capitalize(fieldName);
        try {
            return clazz.getMethod(getterName);
        } catch (NoSuchMethodException e) {
            // Try boolean getter: isFieldName()
            String booleanGetterName = "is" + capitalize(fieldName);
            try {
                Method method = clazz.getMethod(booleanGetterName);
                if (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class) {
                    return method;
                }
            } catch (NoSuchMethodException ex) {
                // Getter not found
            }
        }
        return null;
    }

    /**
     * Finds a field in the class hierarchy.
     *
     * @param clazz     The class to search
     * @param fieldName The field name
     * @return The field, or null if not found
     */
    private Field findField(Class<?> clazz, String fieldName) {
        Class<?> currentClass = clazz;
        while (currentClass != null && currentClass != Object.class) {
            try {
                return currentClass.getDeclaredField(fieldName);
            } catch (NoSuchFieldException e) {
                currentClass = currentClass.getSuperclass();
            }
        }
        return null;
    }

    /**
     * Capitalizes the first letter of a string.
     *
     * @param str The input string
     * @return The capitalized string
     */
    private String capitalize(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        return Character.toUpperCase(str.charAt(0)) + str.substring(1);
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
                    "fieldExtractor requires at least 2 parameters: source object and at least one field name");
        }

        // First parameter is the source object executor
        ExpressionExecutor sourceObjectExecutor = attributeExpressionExecutors[0];

        // Remaining parameters are field names
        this.fieldNames = new String[attributeExpressionExecutors.length - 1];
        List<Attribute.Type> fieldTypes = new ArrayList<>();

        for (int i = 1; i < attributeExpressionExecutors.length; i++) {
            ExpressionExecutor executor = attributeExpressionExecutors[i];
            if (!(executor instanceof ConstantExpressionExecutor)) {
                throw new SiddhiAppValidationException(
                        "Field names must be constant strings, but found dynamic parameter at position " + (i + 1));
            }
            fieldNames[i - 1] = (String) ((ConstantExpressionExecutor) executor).getValue();
            // Default to OBJECT type since we don't know the actual field types at compile time
            fieldTypes.add(Attribute.Type.OBJECT);
        }

        // Create return attributes based on field names
        this.returnAttributes = new ArrayList<>();
        for (int i = 0; i < fieldNames.length; i++) {
            // Use field name as attribute name (replace dots with underscores for valid attribute names)
            String attributeName = fieldNames[i].replace(".", "_");
            returnAttributes.add(new Attribute(attributeName, Attribute.Type.OBJECT));
        }

        return () -> new ExtensionState(sourceObjectExecutor);
    }

    @Override
    public List<Attribute> getReturnAttributes() {
        return returnAttributes;
    }

    @Override
    public ProcessingMode getProcessingMode() {
        return ProcessingMode.BATCH;
    }

    static class ExtensionState extends State {
        private final ExpressionExecutor sourceObjectExecutor;
        private final Map<String, Object> state;

        private ExtensionState(ExpressionExecutor sourceObjectExecutor) {
            this.sourceObjectExecutor = sourceObjectExecutor;
            this.state = new HashMap<>();
        }

        @Override
        public boolean canDestroy() {
            return true;
        }

        @Override
        public synchronized Map<String, Object> snapshot() {
            state.put("sourceObjectExecutor", sourceObjectExecutor);
            return state;
        }

        @Override
        public synchronized void restore(Map<String, Object> map) {
            // Executors are restored automatically by Siddhi framework
        }
    }
}
