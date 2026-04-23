package com.omron.gc.siddhi.extension.smile;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmModel;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmOutputModel;
import com.omron.gc.siddhi.extension.smile.utils.AttributeUtil;
import com.omron.gc.siddhi.extension.smile.utils.ClassTypeUtil;
import com.omron.gc.siddhi.extension.smile.utils.DataModelUtil;
import com.omron.gc.siddhi.extension.smile.utils.MethodInvokeUtil;

import io.siddhi.annotation.Example;
import io.siddhi.annotation.Extension;
import io.siddhi.annotation.Parameter;
import io.siddhi.annotation.ParameterOverload;
import io.siddhi.annotation.util.DataType;
import io.siddhi.core.config.SiddhiQueryContext;
import io.siddhi.core.event.ComplexEvent;
import io.siddhi.core.event.ComplexEventChunk;
import io.siddhi.core.event.stream.MetaStreamEvent;
import io.siddhi.core.event.stream.StreamEvent;
import io.siddhi.core.event.stream.StreamEventCloner;
import io.siddhi.core.event.stream.holder.SnapshotableStreamEventQueue;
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

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * performs kmeans with batch update
 */
@Extension(     name = "execute",
        namespace = "smile",
        description =   "execute the algorithm based on the algorithm description, and the output is the content defined in the algorithm description.",
        parameters = {
                @Parameter(name = "algorithm.config",
                        description = "This is the configuration of algorithm.",
                        type = {DataType.OBJECT,DataType.STRING},
                        dynamic = false,
                        optional = false)

        },
        parameterOverloads = {
                @ParameterOverload(parameterNames = { "algorithm.config","..."}),
        },
        returnAttributes = {

        }, examples = { @Example(syntax = "define stream InputStream (configPath string, value1 string, value2 string);\n"
        + "@info(name = 'algorithm')\n"
        + "from InputStream#spc:smile:execute(configPath,value1, value2)\n"
        + "select out1, out2, ....\n"
        + "insert into OutputStream;",
        description = "This extension interprets the execution in terms of the algorithm description, and the output is the content defined in the algorithm description.") })
public class SmileStreamProcessorExtension  extends StreamProcessor<SmileStreamProcessorExtension.ExtensionState> {

        private static Logger logger = LoggerFactory.getLogger(SmileStreamProcessorExtension.class);
        private  List<Attribute> attributes;
        private static Gson gson = new Gson();

        @Override
        public void start() {
        }

        @Override
        public void stop() {
        }

        @Override
        protected  void process(ComplexEventChunk<StreamEvent> complexEventChunk, Processor processor,
                               StreamEventCloner streamEventCloner, ComplexEventPopulater complexEventPopulater,
                               ExtensionState extensionState) {
            List<ComplexEventChunk<StreamEvent>> streamEventChunks = new ArrayList<>();
            synchronized (this) {
            //1.判断extensionState 是否已初始化
            if(!extensionState.isInitialized){
                try {
                    extensionState.initState(complexEventChunk);
                } catch (ClassNotFoundException e) {
                    throw new RuntimeException(e);
                } catch (NoSuchMethodException e) {
                    throw new RuntimeException(e);
                } catch (InstantiationException e) {
                    throw new RuntimeException(e);
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
            }

                ComplexEventChunk<StreamEvent> outputStreamEventChunk = new ComplexEventChunk<>();
                StreamEvent outStreamEvent = null;
                int c=0;
                while (complexEventChunk.hasNext()) {
                    c++;
                    StreamEvent streamEvent = complexEventChunk.next();
                    outStreamEvent = streamEventCloner.copyStreamEvent(streamEvent);
                    complexEventChunk.remove();
                    //2.记录event, 判断条件满足
                    extensionState.queueEvent(streamEvent,streamEventCloner);
                    // logger.info("=========================================================================:::::::::::"+c);
                }
                try {
                    //3.满足条件后
                        Object[] processResult = extensionState.calculateEvents();
                        if( processResult != null ){
                            //将结果输出到 outputStreamEventChunk
                            int index = 0;
                            boolean isArray = false;
                            int ouputArrayLength = 0;
                            Object[] cloneResult = new Object[processResult.length + 1];
                            //用于存放数组元素及其返回值索引
                            LinkedHashMap<Integer,String[]> linkedHashMap = new LinkedHashMap();
                            for (int i = 0; i < processResult.length; i++) {

                                if (processResult[i] instanceof java.lang.String
                                        && processResult[i].toString().contains("[")
                                        && processResult[i].toString().contains("]")) {                                            
                                    String convertType = extensionState.getConvertType(i);
                                    if (!convertType.equalsIgnoreCase("String")) {
                                        isArray = true;
                                        String res = processResult[i].toString().replace("[", "").replace("]", "");
                                        // logger.info(" res:" + res);
                                        String[] resArray = res.split(",");
                                        logger.info(" res:" + resArray.length);
                                        linkedHashMap.put(index, resArray);
                                        if (resArray.length > ouputArrayLength) {
                                            ouputArrayLength = resArray.length;
                                        }
                                    } else {
                                        cloneResult[i] = processResult[i];
                                    }

                                } else {
                                    cloneResult[i] = processResult[i];
                                }
                                index++;
                            }

                            //无数组的情况
                            if(!isArray){
                                // logger.info("process ============================is not array===================== " );
                                cloneResult[processResult.length] = "true";
                                complexEventPopulater.populateComplexEvent(outStreamEvent, cloneResult);
                                outputStreamEventChunk.add(outStreamEvent);
                                streamEventChunks.add(outputStreamEventChunk);
                            }else{
                                // logger.info("process ============================is array===================== " );
                                //默认处理输出数组长度等长
                                for(int i = 0 ;i < ouputArrayLength; i++){
                                    Object[] resultObject = cloneResult;

                                    for(Map.Entry entry:linkedHashMap.entrySet()){
                                        //key:数组数据所在的索引
                                        int key = (int) entry.getKey();
                                        String[] value = (String[]) entry.getValue();
                                        // resultObject[key] = value[i].trim();
                                        String type = attributes.get(key).getType().name();
//                                        resultObject[key] = value[i].trim();
                                        resultObject[key] = MethodInvokeUtil.getSingleValue(value[i].trim(),type);
                                    }


                                    if((i+1) == ouputArrayLength){
                                        resultObject[processResult.length] = "true";
                                    }else{
                                        resultObject[processResult.length] = "false";
                                    }
                                    StreamEvent outputStreamEvent = streamEventCloner.copyStreamEvent(outStreamEvent);
                                    outputStreamEvent.setType(ComplexEvent.Type.CURRENT);
                                    complexEventPopulater.populateComplexEvent(outputStreamEvent,resultObject);
                                    outputStreamEventChunk.add(outputStreamEvent);
                                    if (outputStreamEventChunk.hasNext()) {
                                        streamEventChunks.add(outputStreamEventChunk);
                                        // outputStreamEventChunk = new ComplexEventChunk<>();
                                    }
                                }
                            }
                        }
                } catch (Exception e) {
                    logger.error(String.valueOf(e),e);
                    e.printStackTrace();
                    extensionState.reset();
                    throw new SiddhiAppRuntimeException(
                            "An error occurred while getting the passed parameter value. Please check the passed parameter and enter it in the format specified.");
                }
                // 4. 输出结果
               nextProcessor.process(outputStreamEventChunk);
                // for (ComplexEventChunk<StreamEvent> outputEventChunk : streamEventChunks) {
                //     nextProcessor.process(outputEventChunk);
                // }
            }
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
            //Add all dynamic parameters
            ExpressionExecutor algorithmNameAttribute = attributeExpressionExecutors[0];
            if (!(algorithmNameAttribute instanceof ConstantExpressionExecutor)) {
                throw new SiddhiAppValidationException("AlgorithmWindow window's algorithm.name(1st) parameter " +
                        "'algorithm.name' should be a constant but found a dynamic parameter " +
                        algorithmNameAttribute.getClass().getCanonicalName());
            }            

            JsonObject configJsonObject = DataModelUtil.getConfiguration((String)((ConstantExpressionExecutor) algorithmNameAttribute).getValue());

            AlgorithmModel algorithmModel = DataModelUtil.getAlgorithmModel(configJsonObject);
            //设置返回的属性
            attributes = AttributeUtil.setAttributes(algorithmModel);
            // 参数初始化到PpkExtensionState中
            return () -> new ExtensionState(streamEventClonerHolder,algorithmModel,algorithmNameAttribute,attributeExpressionExecutors);
        }

        @Override
        public List<Attribute> getReturnAttributes() {
            return attributes;
        }

        @Override
        public ProcessingMode getProcessingMode() {
            return ProcessingMode.BATCH;
        }


        static class ExtensionState extends State {
            private AlgorithmModel algorithmModel;
            private Method method;
            private Object clazzObj;

            private SnapshotableStreamEventQueue waitCalculateEventQueue = null ;
            private ExpressionExecutor algorithmNameAttribute;
            private ExpressionExecutor[] attributeExpressionExecutors;
            StreamEvent stateStreamEvent = null;
            private final Map<String, Object> state;
            private int numberOfEventsReceived;

            /**初始化参数**/
            private boolean isInitialized = false;//是否已初始化

            private synchronized String getConvertType(int index){
                AlgorithmOutputModel outputModel = algorithmModel.getOutputModelByIndex(index);
                String convertType = "";
                if (outputModel != null && StringUtils.isNotEmpty(outputModel.getConvertType()) ){
                        convertType = outputModel.getConvertType();
                    }
                return convertType;
            }

            /**
             * 初始化参数 设置初始化状态
             * @param complexEventChunk
             */
            private synchronized void initState(ComplexEventChunk<StreamEvent> complexEventChunk) throws ClassNotFoundException, NoSuchMethodException, InstantiationException, IllegalAccessException {
                if(complexEventChunk.hasNext()){
                    Class clazz = MethodInvokeUtil.getClassByName(algorithmModel.getClassName());
                    method = ClassTypeUtil.getMethodByAlgorithmModel(clazz,algorithmModel);
                    logger.info("initState method:{}:" , method );

                    if(ClassTypeUtil.clazzMap.containsKey(clazz)){
                        clazzObj = ClassTypeUtil.clazzMap.get(clazz);
                    }else{
                        if(Modifier.isStatic(method.getModifiers())){
                            clazzObj= clazz;
                        }else{
                            clazzObj = clazz.newInstance();
                        }
                        ClassTypeUtil.clazzMap.put(clazz,clazzObj);
                    }

                    isInitialized = true;
                }

            }

            /**
             * @param streamEventClonerHolder
             */
            private ExtensionState(StreamEventClonerHolder streamEventClonerHolder,AlgorithmModel algorithmModel,ExpressionExecutor algorithmNameAttribute,ExpressionExecutor[] attributeExpressionExecutors) {
                this.state = new HashMap<>();
                this.numberOfEventsReceived = 0;
                this.algorithmModel = algorithmModel;
                this.algorithmNameAttribute = algorithmNameAttribute;
                this.attributeExpressionExecutors = attributeExpressionExecutors;
                this.waitCalculateEventQueue = new SnapshotableStreamEventQueue(streamEventClonerHolder);
            }

            /**
             * 处理每个event,将event存入到 waitCalculateEventQueue并判断是否满足条件
             * @param streamEvent
             * @param streamEventCloner
             * @return
             */
            private synchronized  void queueEvent(StreamEvent streamEvent, StreamEventCloner streamEventCloner){
                if(streamEvent.getType().equals(ComplexEvent.Type.CURRENT)){
                    numberOfEventsReceived++;
                    waitCalculateEventQueue.add(streamEvent);
                    stateStreamEvent = streamEventCloner.copyStreamEvent(streamEvent);
                }

            }

            /**
             * 处理待计算的 events ,将数据从waitCalculateEventQueue 中读取出来，调用ppk计算
             * @return
             * @throws Exception
             */
            private synchronized  Object[] calculateEvents() throws Exception{
                Object[] outObject = new Object[0];
                synchronized(waitCalculateEventQueue){
                    if(waitCalculateEventQueue.hasNext()) {
                    Object[] values = MethodInvokeUtil.getValues(waitCalculateEventQueue, attributeExpressionExecutors, algorithmModel, numberOfEventsReceived,stateStreamEvent);
                    // logger.info("calculateEvents ============================values=====================:" +values.length);
                    Object result = ClassTypeUtil.invokeMethodCompatibility(method, clazzObj, values,algorithmModel);
                    // logger.info("calculateEvents ============================result=====================:" +result );
                    outObject = MethodInvokeUtil.getResult(algorithmModel,result);
                    reset();//调用后 重置状态{计数+队列}
                    }
                }
                return outObject;
            }

            /**
             * 重置状态
             */
            private void reset(){
                numberOfEventsReceived = 0;
                waitCalculateEventQueue.clear();
                stateStreamEvent = null;
            }

            /**
             * 获取当前接收的数据量
             * @return
             */
            public int getNumberOfEventsReceived(){
                return numberOfEventsReceived;
            }

            @Override
            public boolean canDestroy() {
                return numberOfEventsReceived == 0;
            }


            @Override
            public synchronized Map<String, Object> snapshot() {

                state.put("algorithmModel", algorithmModel);
                state.put("method", method);
                state.put("clazzObj", clazzObj);
                state.put("waitCalculateEventQueue", waitCalculateEventQueue);
                state.put("algorithmNameAttribute", algorithmNameAttribute);
                state.put("numberOfEventsReceived", numberOfEventsReceived);
                state.put("isInitialized", isInitialized);
                state.put("attributeExpressionExecutors", attributeExpressionExecutors);
                return state;
            }

            @Override
            public synchronized void restore(Map<String, Object> map) {
                algorithmModel = (AlgorithmModel) map.get("algorithmModel");
                method = (Method) map.get("method");
                clazzObj = map.get("clazzObj");
                waitCalculateEventQueue = (SnapshotableStreamEventQueue) map.get("waitCalculateEventQueue");
                algorithmNameAttribute = (ExpressionExecutor) map.get("algorithmNameAttribute");
                numberOfEventsReceived = (int) map.get("numberOfEventsReceived");
                isInitialized = (boolean) map.get("isInitialized");
                attributeExpressionExecutors = (ExpressionExecutor[]) map.get("attributeExpressionExecutors");
            }
        }



}
