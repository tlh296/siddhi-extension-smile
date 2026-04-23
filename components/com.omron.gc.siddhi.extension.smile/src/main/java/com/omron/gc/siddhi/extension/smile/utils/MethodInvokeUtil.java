package com.omron.gc.siddhi.extension.smile.utils;

import com.google.gson.Gson;
import io.siddhi.core.event.stream.StreamEvent;
import io.siddhi.core.event.stream.holder.SnapshotableStreamEventQueue;
import io.siddhi.core.executor.ExpressionExecutor;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.omron.gc.siddhi.extension.smile.model.AlgorithmModel;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmOutputModel;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmParameterModel;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmReturnTypeModel;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class MethodInvokeUtil {

    private static Logger logger = LoggerFactory.getLogger(MethodInvokeUtil.class);
    private static Gson gson = new Gson();
    /**
     * 获取需要调用的算法
     * @return
     */
    public static Method getMethod(){

        return null;
    }

    /**
     * 根据类名称获取 该类加载器下的 class
     * @param className
     * @return
     * @throws ClassNotFoundException
     */
    public static Class getClassByName(String className) throws ClassNotFoundException {
//        logger.info("MethodInvokeUtil getClassByName className:" + className);
        ClassLoader classLoader = MethodInvokeUtil.class.getClassLoader();
        Class clazz = classLoader.loadClass(className);
//        logger.info("MethodInvokeUtil getClassByName clazz:" + clazz);
        return clazz;
    }

    /**
     *
     * @param waitCalculateEventQueue
     * @param attributeExpressionExecutors
     * @param algorithmModel
     * @param numberOfEventsReceived
     * @return
     */
    public static Object[] getValues(SnapshotableStreamEventQueue waitCalculateEventQueue, ExpressionExecutor[] attributeExpressionExecutors,AlgorithmModel algorithmModel,int numberOfEventsReceived,StreamEvent stateStreamEvent){
        Object[] values = new Object[algorithmModel.getParameters().length];
        String[][] pValues = getValuesFromEvent(waitCalculateEventQueue,attributeExpressionExecutors,numberOfEventsReceived,algorithmModel);
        //读取参数 并进行数据类型转换
            for(int i = 0;i<algorithmModel.getParameters().length;i++){
                AlgorithmParameterModel parameterModel = algorithmModel.getParameterModelByIndex(i);
                if(parameterModel == null){
                    return null;
                }
                String invokeType = parameterModel.getInvokeType();
                invokeType = invokeType != null ? invokeType : parameterModel.getType();
                    if(invokeType.contains("[]")){ // 为数组
//                        String[] eventValues = getValuesFromEvent(waitCalculateEventQueue,attributeExpressionExecutors,numberOfEventsReceived,i);
                        String[] eventValues = pValues[i];
                        setValues(values,eventValues,i,invokeType);
                    }else{ //非数组
                        Object eventValue = getValueFromEvent(stateStreamEvent,attributeExpressionExecutors,i);
                        values[i] = getSingleValue(eventValue,invokeType);
                    }
            }
        return values;
    }


    /**
     * 构造返回结果
     * @param algorithmModel
     * @param res
     * @return
     */
    public static Object[] getResult(AlgorithmModel algorithmModel,Object res ){
//        logger.info("getResult:" + res);
        int resultLength = algorithmModel.getOutputs().length;
        Object[] outObject = new Object[resultLength];
//        outObject[0] = "false";
        AlgorithmReturnTypeModel returnTypeModel = algorithmModel.getReturnType();
        String returnType = returnTypeModel.getName();
        if(returnType.contains("[]")){
            if(returnType.contains("Object[]")){
                Object[] returnTypeResult = (Object[]) res;
                AlgorithmOutputModel[] outputModel = algorithmModel.getOutputs();
                for(int i=0;i<resultLength;i++){
                    AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
                    String type = output.getType();
                    int resultIndex = output.getResultIndex();
                    if(type.contains("[]")){
                        if(type.contains("int")){
                            int[] outputTypeData = null;
                            outputTypeData = (int[])returnTypeResult[resultIndex];
                            outObject[i] =  Arrays.toString(outputTypeData);
                        }else if(type.contains("double")){
                            double[] outputTypeData = null;
                            outputTypeData = (double[]) returnTypeResult[resultIndex];
                            outObject[i] =  Arrays.toString(outputTypeData);
                        } else if(type.contains("float")){
                            float[] outputTypeData = null;
                            outputTypeData =  (float[]) returnTypeResult[resultIndex];
                            outObject[i] =  Arrays.toString(outputTypeData);
                        }else if(type.contains("byte")){
                            byte[] outputTypeData = null;
                            outputTypeData = (byte[]) returnTypeResult[resultIndex];
                            outObject[i] =  Arrays.toString(outputTypeData);
                        }
                    }else{
                        outObject[i] = getSingleValue(returnTypeResult[resultIndex],type);
                    }
                }
            }else if(returnType.contains("double[]")){
                double[] returnTypeResult = (double[]) res;
                for(int i=0;i<resultLength;i++){
                    AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
                    String type = output.getType();
                    if(type.equals("double[]")){
                        outObject[i] =  Arrays.toString(returnTypeResult);
                    }
                }
            }else if(returnType.contains("int[]")){
                int[] returnTypeResult = (int[]) res;
                for(int i=0;i<resultLength;i++){
                    AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
                    String type = output.getType();
                    if(type.equals("int[]")){
                        outObject[i] =  Arrays.toString(returnTypeResult);
                    }
                }
            }
        }else if(returnType.contains("String")){
            String returnTypeResult = (String) res;
            for(int i=0;i<resultLength;i++){
                AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
                String type = output.getType();
                outObject[i] = getSingleValue(returnTypeResult,type);
            }
        }else if(returnType.contains("double")){
            double returnTypeResult = (double) res;
            for(int i=0;i<resultLength;i++){
                AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
                String type = output.getType();
                outObject[i] = getSingleValue(returnTypeResult,type);
            }
        }else if(returnType.contains("Number")){
            Number returnTypeResult = (Number) res;
            for(int i=0;i<resultLength;i++){
                AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
                String type = output.getType();
                outObject[i] = getSingleValue(returnTypeResult,type);
            }
//        }else if(returnType.contains("Object")){
//            Object returnTypeResult = res;
//            for(int i=0;i<resultLength;i++){
//                AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
//                String type = output.getType();
//                outObject[i] = getSingleValue(returnTypeResult,type);
//            }
        }else{
            Object returnTypeResult = res;
            for(int i=0;i<resultLength;i++){
                AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
                String type = output.getType();
                outObject[i] = getSingleValue(returnTypeResult,type);
            }
//            logger.error("This value cannot be converted please check!");
        }
        return outObject;
    }

     /****************************************************************************/

    /**
     * 根据数据类型向 数组中设置值
     * @param target
     * @param values
     * @param index
     * @param type
     */
     private static void setValues(Object[] target,String[] values,int index,String type){
         Class<?> clazz1 = ClassTypeUtil.getArrayClass(type);
         target[index] =  gson.fromJson(values[0], clazz1);
//         if(type.contains("double")){
//             target[index] = getDoubleValues(values);
//         }else if(type.contains("int")){
//             target[index] = getIntValues(values);
//         }else if(type.contains("Inter")){
//            target[index] = getIntegerValues(values);
//         }else if(type.contains("Object")){
//             target[index] = getObjectValues(values);
//         }else{
//             logger.error("setValues Please check type of value!");
//         }
     }


    /**
     * 从EventQueue中获取所有数据,将数据存为 string数组
     * @param waitCalculateEventQueue
     * @param attributeExpressionExecutors
     * @param numberOfEventsReceived
     * @param pIndex
     * @return
     */
    private static String[] getValuesFromEvent(SnapshotableStreamEventQueue waitCalculateEventQueue, ExpressionExecutor[] attributeExpressionExecutors, int numberOfEventsReceived ,int pIndex){
        String[] values = new String[numberOfEventsReceived];
        int index = 0;
        while (waitCalculateEventQueue.hasNext()) {
            StreamEvent streamEvent = waitCalculateEventQueue.next();
            Object valueObj = attributeExpressionExecutors[pIndex + 1].execute(streamEvent);
            values[index] = String.valueOf(valueObj);
            index++;
        }
//        logger.info("getValuesFromEvent values:" + Arrays.toString(values));
        return values;
    }

    /**
     * 获取 聚合的数据，存在多个聚合数据的情况
     * 返回二维数组，第一维：参数索引，第二维：数据
     * @param waitCalculateEventQueue
     * @param attributeExpressionExecutors
     * @param numberOfEventsReceived
     * @param algorithmModel
     * @return
     */
    private static String[][] getValuesFromEvent(SnapshotableStreamEventQueue waitCalculateEventQueue,   ExpressionExecutor[] attributeExpressionExecutors,
                                               int numberOfEventsReceived ,AlgorithmModel algorithmModel){
        //先判断有哪些需要聚合的参数
//        String[] values = new String[numberOfEventsReceived];
        String[][] pValues = new String[algorithmModel.getParameters().length][numberOfEventsReceived];
        int index = 0;
        while (waitCalculateEventQueue.hasNext()) {
            StreamEvent streamEvent = waitCalculateEventQueue.next();
            for(int i = 0;i<algorithmModel.getParameters().length;i++){
                Object valueObj = attributeExpressionExecutors[i + 1].execute(streamEvent);
                String value = String.valueOf(valueObj);
                pValues[i][index] =value;
            }

            index++;
        }
        /*for(int j =0 ;j < pValues.length;j++){
            logger.info("getValuesFromEvent values:" + Arrays.toString(pValues[j]));
        }*/

        return pValues;
    }


    /**
     * 从event中取出单值
     * @param stateStreamEvent
     * @param attributeExpressionExecutors
     * @param pIndex
     * @return
     */
    private static Object getValueFromEvent(StreamEvent stateStreamEvent, ExpressionExecutor[] attributeExpressionExecutors, int pIndex){
        Object valueObj =  null;
        if (stateStreamEvent != null) {
            valueObj = attributeExpressionExecutors[pIndex + 1].execute(stateStreamEvent);
        }
        return valueObj;
    }

    /**
     * 获取double[]
     * @param eventValues
     * @return
     */
    private static double[] getDoubleValues(String[] eventValues){
        List<Double> doubles = Arrays.stream(eventValues)  
                .flatMap(str -> Arrays.stream(str.split(",")))  
                .map(Double::parseDouble)  
                .collect(Collectors.toList());  
        
        double[] value = doubles.stream().mapToDouble(Double::doubleValue).toArray(); 
        return value;
    }

    /**
     * 获取 Integer[]
     * @param eventValues
     * @return
     */
    private static Integer[] getIntegerValues(String[] eventValues){
        List<Integer> integer = Arrays.stream(eventValues)  
                .flatMap(str -> Arrays.stream(str.split(",")))
                .map(String::trim)  
                .map(Integer::parseInt)  
                .collect(Collectors.toList());  
        
        Integer[] value = integer.stream().toArray(Integer[]::new); 
        return value;
    }

    /**
     * 获取int[]
     * @param eventValues
     * @return
     */
    private static int[] getIntValues(String[] eventValues){
        List<Integer> integer = Arrays.stream(eventValues)  
                .flatMap(str -> Arrays.stream(str.split(","))) 
                .map(String::trim)  
                .map(Integer::parseInt)  
                .collect(Collectors.toList());          
        int[] value = integer.stream().mapToInt(Integer::intValue).toArray(); 
        return value;
    }


    /**
     * Object[]
     * @param eventValues
     * @return
     */
    private static Object[] getObjectValues(String[] eventValues){
        Object[] value = new Object[eventValues.length];
        for(int i = 0; i < eventValues.length; i++){
            value[i] = eventValues[i];
        }
        return value;
    }

    /**
     * 处理单值类型
     * @param valueObj
     * @param type
     * @return
     */
    public static Object getSingleValue(Object valueObj,String type){
        Object value = null;
        String valueString = String.valueOf(valueObj);
        String strValue = valueString.replaceAll("\\[","").replaceAll("\\]","");

        type = type.toLowerCase();
        if(type.equals("string")){
            value = strValue;
        }else if(type.equals("double")){
            value = Double.valueOf(strValue);
        }else if(type.equals("int")){
            value = Integer.valueOf(strValue);
        }else if(type.equals("float")){
            value = Float.valueOf(strValue);
        }else if(type.equals("boolean")||type.equals("bool")){
            value = strValue.equals("true") ? true : false;
        }else if(type.equals("object")){
            value = valueObj;
//        }else if(type.equals("object")){
//            value = valueObj;
        }else{
            value = valueObj;
//            logger.error("getSingleValue Please check type of value!");
        }
        return value;
    }
}
