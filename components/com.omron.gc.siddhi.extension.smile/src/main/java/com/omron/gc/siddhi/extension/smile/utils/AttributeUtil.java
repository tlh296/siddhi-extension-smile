package com.omron.gc.siddhi.extension.smile.utils;


import com.google.gson.JsonObject;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmModel;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmOutputModel;

import io.siddhi.query.api.definition.Attribute;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 设置extension返回的属性
 */
public class AttributeUtil {
    private static Logger logger = LoggerFactory.getLogger(AttributeUtil.class);
    /**
     * 根据算法描述信息设置返回属性
     * @param algorithmModel
     * @return
     */
    public static List<Attribute> setAttributes(AlgorithmModel algorithmModel ){
        //设置返回的属性
        List<Attribute> attributes = new ArrayList<>();

        AlgorithmOutputModel[] outputModel = algorithmModel.getOutputs();
        for(int i=0;i<outputModel.length;i++){
            AlgorithmOutputModel output = algorithmModel.getOutputModelByIndex(i);
            String name = output.getName();
            String type = output.getConvertType();
            if (StringUtils.isEmpty(type)){
                type = output.getType();
            }
            ClassTypeUtil.setExtensionAttribute(attributes,name,type);
        }
        //TODO 这里添加个固定的输出 flag，标识是否为数组输出的最后一个
        attributes.add(new Attribute("outflag",Attribute.Type.STRING));
/*        for(Attribute attr:attributes){
            System.out.println("setAttributes:" + attr.getName() +"  " + attr.getType());
        }*/
        return attributes;
    }


    /**
     * 根据 属性名称和属性类型 获取Attribute对象
     * @param attributeName
     * @param attributeType
     * @return
     */
    public static Attribute getAttribute(String attributeName,String attributeType){
         attributeName = attributeName.trim();
        if(StringUtils.isNotBlank(attributeName) && StringUtils.isNotBlank(attributeType) ){
            String type = attributeType.toUpperCase().trim();
            if(type.equals(Attribute.Type.STRING.name())){
                return new Attribute(attributeName,Attribute.Type.STRING);
            }

            if(type.equals(Attribute.Type.INT.name())){
                return new Attribute(attributeName,Attribute.Type.INT);
            }

            if(type.equals(Attribute.Type.LONG.name())){
                return new Attribute(attributeName,Attribute.Type.LONG);
            }

            if(type.equals(Attribute.Type.FLOAT.name())){
                return new Attribute(attributeName,Attribute.Type.FLOAT);
            }

            if(type.equals(Attribute.Type.DOUBLE.name())){
                return new Attribute(attributeName,Attribute.Type.DOUBLE);
            }

            if(type.equals(Attribute.Type.BOOL.name())){
                return new Attribute(attributeName,Attribute.Type.BOOL);
            }

            if(type.equals(Attribute.Type.OBJECT.name())){
                return new Attribute(attributeName,Attribute.Type.OBJECT);
            }
        }

        return null;
    }

    /**
     * 数值类型转换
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
        }else{
            logger.info("getSingleValue Please check type of value!");
        }
        return value;
    }

    /**
     * 设置值 JsonObject
     * @param metadata
     * @param attributeName
     * @param value
     * @param type
     * @return
     */
    public static void setSingleValue(JsonObject metadata,String attributeName,Object value,String type){
        String valueString = String.valueOf(value);
        type = type.toLowerCase();
        if(type.equals("string")){
            metadata.addProperty(attributeName,valueString);
        }else if(type.equals("double")){
            metadata.addProperty(attributeName,Double.valueOf(valueString));
        }else if(type.equals("int")){
            metadata.addProperty(attributeName,Integer.valueOf(valueString));
        }else if(type.equals("float")){
            metadata.addProperty(attributeName,Float.valueOf(valueString));
        }else if(type.equals("boolean")||type.equals("bool")){
            metadata.addProperty(attributeName,valueString.equals("true") ? true : false);
        }else if(type.equals("object")){
            JsonObject dataJson = JsonObjectConvert.objectToJsonObject(value);
            JsonObjectConvert.copyTo(dataJson,metadata);
        }else{
            logger.info("setSingleValue Please check type of value!");
        }
    }

    /**
     * 设置值 Object[]
     * @param returnObj
     * @param value
     * @param type
     * @return
     */
    public static void setSingleValue(Object[] returnObj,int index,Object value,String type){
        String valueString = String.valueOf(value);
        type = type.toLowerCase();
        if(type.equals("string")){
            returnObj[index] = valueString;
        }else if(type.equals("double")){
            returnObj[index] = Double.valueOf(valueString);
        }else if(type.equals("int")){
            returnObj[index] = Integer.valueOf(valueString);
        }else if(type.equals("float")){
            returnObj[index] = Float.valueOf(valueString);
        }else if(type.equals("boolean")||type.equals("bool")){
            returnObj[index] = valueString.equals("true") ? true : false;
        }else{
            logger.info("setSingleValue Please check type of value!");
        }
    }
}
