package com.omron.gc.siddhi.extension.smile.utils;

import io.siddhi.query.api.definition.Attribute;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.omron.gc.siddhi.extension.smile.model.AlgorithmModel;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmParameterModel;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ClassTypeUtil {
    private static Logger logger = LoggerFactory.getLogger(ClassTypeUtil.class);
    public static Map<Class,Object> clazzMap = new HashMap<>();
    /**
     * 根据传入的参数获取对应的class
     * @param name
     * @return
     */
    private static Class getClassByName(String name){
        if(name == null || name.length() == 0 ){
            return null;
        }
        name = name.trim();
        Class clazz = null;
        switch (name) {
            case "int":
                clazz = int.class;
                break;
            case "Object[]":
                clazz = Object[].class;
                break;
            case "double[]":
                clazz = double[].class;
                break;
            case "double[][]":
                clazz = double[][].class;
                break;
            case "double":
                clazz = double.class;
                break;
            case "String":
                clazz = String.class;
                break;
            case "String[]":
                clazz = String[].class;
                break;
            case "int[]":
                clazz = int[].class;
                break;
            default:
                try {
                    clazz = Class.forName(name);
                } catch (ClassNotFoundException e) {
                    throw new RuntimeException(e);
                }
        }
        return clazz;
    }

    /**
     *
     * @param typeName
     * @return
     * @throws ClassNotFoundException
     */
    public static Class<?> getArrayClass(String typeName) {
        int dim = 0;
        while (typeName.endsWith("[]")) {
            dim++;
            typeName = typeName.substring(0, typeName.length() - 2);
        }
        Class<?> baseClass = getClassByName(typeName);
        if (baseClass == null) {
            try {
                baseClass = Class.forName(typeName);
            } catch (ClassNotFoundException e) {
                throw new RuntimeException(e);
            }
        }
        return Array.newInstance(baseClass, new int[dim]).getClass();
    }

    /**
     * 反射获取方法
     * @param args
     * @return
     */
    public static Method getMethodByParameter(Class clazz, String methodName, AlgorithmParameterModel[] args) throws NoSuchMethodException {
        int length = args.length;
        if(length <= 0 ){
            return clazz.getMethod(methodName);
        }else{
            Class[] clazzs = new Class[length];
            for(int i = 0 ;i < length; i++){
                clazzs[i] = getClassByName(args[i].getType());
            }
            return clazz.getMethod(methodName,clazzs);
        }

    }

    /**
     * 根据算法描述信息获取到方法
     * @param clazz
     * @param algorithmModel
     * @return
     */
    public static Method getMethodByAlgorithmModel(Class clazz, AlgorithmModel algorithmModel) throws NoSuchMethodException {
//        logger.info("getMethodByAlgorithmModel {}:" , clazz );
        String methodWithParameter = algorithmModel.getFullMethodName();
        String methodName = algorithmModel.getMethodName();
        String[] parameters = getParameters(methodWithParameter);
        int length = parameters.length;
        if(length <= 0 ){
            return clazz.getMethod(methodName);
        }else{
            Class[] clazzs = new Class[length];
            for(int i = 0 ;i < length; i++){
                clazzs[i] = getClassByName(parameters[i]);
            }
            return clazz.getMethod(methodName,clazzs);
        }
    }

    /**
     * 从 methodWithParameter 中获取 参数数组
     * @param methodWithParameter
     * @return
     */
    private static String[] getParameters(String methodWithParameter){
        String[] parameters = new String[0];
        if(StringUtils.isNotEmpty(methodWithParameter)){
            String methodParameter = methodWithParameter.substring(methodWithParameter.indexOf("(") + 1 ,methodWithParameter.indexOf(")"));
            if(StringUtils.isNotEmpty(methodParameter)){
                parameters = methodParameter.split(",");
            }
        }
        return parameters;
    }



    /**
     * 执行方法 TODO 待补充对参数的赋值处理
     * @param method
     * @param instance
     * @param values
     * @return
     * @throws InvocationTargetException
     * @throws IllegalAccessException
     */
    public static Object invokeMethod(Method method,Object instance,Object[] values) throws InvocationTargetException, IllegalAccessException {
        Object object = null;
        int length = values.length;
        if(length <= 0 ){
            object =  method.invoke(instance);
        }else{
            Object[] invokeObject = new Object[length];
            for(int i = 0 ;i < length; i++){
                if(values[i].getClass().isArray()){
                    //当参数为数组，需要判读数组的类型，这里待枚举完善 TODO
                    if(values[i].getClass().getTypeName().contains("double") || values[i].getClass().getTypeName().contains("int")){
                        invokeObject[i] = values[i];
                    }else{
                        invokeObject[i] = new Object[]{values[i]};
                    }
                }else{
                    invokeObject[i] = values[i];
                }
            }
            object =  method.invoke(instance,invokeObject);
        }
        return object;
    }


    public static Object invokeMethodCompatibility(Method method,Object instance,Object[] values,AlgorithmModel algorithmModel) throws InvocationTargetException, IllegalAccessException {
        Object object = null;
        int length = values.length;
        Object[] invokeObject = null;
        if(length <= 0 ){
            object =  method.invoke(instance);
        }else {
            if (StringUtils.isNotEmpty(algorithmModel.getJarFileType()) && algorithmModel.getJarFileType().equals("matlab")) {
                invokeObject = makeMatlabParameter(values);
            }else{
                invokeObject = makeParameter(method, values);
            }
            object = method.invoke(instance, invokeObject);        
        }
        return object;
    }

    /**
     * 设置返回到siddhi app的属性
     * @param attributes
     * @param name
     * @param type
     * @return
     */
    public static List<Attribute> setExtensionAttribute(List<Attribute> attributes,String name,String type){

        type = type.toLowerCase();
        if(type.contains("string")){
            attributes.add(new Attribute(name, Attribute.Type.STRING));
        }else if(type.contains("int")){
            attributes.add(new Attribute(name, Attribute.Type.INT));
        }else if(type.contains("object")){
            attributes.add(new Attribute(name, Attribute.Type.OBJECT));
        }else if(type.contains("long")){
            attributes.add(new Attribute(name, Attribute.Type.LONG));
        }else if(type.contains("float")){
            attributes.add(new Attribute(name, Attribute.Type.FLOAT));
        }else if(type.contains("double")){
            attributes.add(new Attribute(name, Attribute.Type.DOUBLE));
        }else if(type.equals("bool")) {
            attributes.add(new Attribute(name, Attribute.Type.BOOL));
        }else{
            attributes.add(new Attribute(name,Attribute.Type.OBJECT));
        }
        return attributes;
    }


    private static Object[] makeMatlabParameter(Object[] values){
        int length = values.length;
        Object[] invokeObject = new Object[2];
        invokeObject[0]=values[0];
        Object[] matlabSecInvokeObject = new Object[length-1];
        for (int i = 1; i < length; i++) {
            matlabSecInvokeObject[i-1]=values[i];        
        }
        invokeObject[1]=matlabSecInvokeObject;

        return invokeObject;

    };

    private static Object[] makeParameter(Method method, Object[] values){
        int length = values.length;
        int parameterLength = method.getParameterTypes().length;
        Object[] invokeObject = new  Object[parameterLength];

        
        if(parameterLength==length){
            invokeObject = values;
        }else if(parameterLength<length){
            double[][] invokeSegObject = new double[length-parameterLength+1][];
            String[] invokeSegObject1= new String[length-parameterLength+1];
            String type ="";
            for (int i = 0; i < length; i++) {
                if(i<parameterLength-1){
                    invokeObject[i]=values[i]; 
                }else{
                    if (values[i].getClass().getTypeName().contains("double") || values[i].getClass().getTypeName().contains("int")) {
                        invokeSegObject[i-parameterLength+1] = (double[]) values[i];
                        type="number";
                    } else if(values[i].getClass().getTypeName().contains("String")){
                        invokeSegObject1[i-parameterLength+1] = (String) values[i];
                        type="string";
                       
                    }
                }
            }
            type = type.toLowerCase();
            if(type.equals("string")){
                invokeObject[parameterLength-1]=invokeSegObject1;
            }else if(type.equals("number")){
                invokeObject[parameterLength-1]=invokeSegObject;
            }else {
                logger.info("可变参数的类型必须为double或者int或者string"); 
            }
        } else {
            System.arraycopy(values, 0, invokeObject, 0, length);
        }
        return invokeObject;
    }

}
