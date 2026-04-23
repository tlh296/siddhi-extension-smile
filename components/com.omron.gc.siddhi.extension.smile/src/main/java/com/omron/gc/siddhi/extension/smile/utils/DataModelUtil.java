package com.omron.gc.siddhi.extension.smile.utils;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmModel;
import com.omron.gc.siddhi.extension.smile.model.AlgorithmStreamFieldModel;
import com.omron.gc.siddhi.extension.smile.model.SegmentModel;

import io.siddhi.query.api.definition.Attribute;
import org.apache.karaf.main.ConfigProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 获取数据的工具类，主要是根据名称等关键信息通过getConfig从ms查询相关的数据
 */
public class DataModelUtil {
    private static Logger logger = LoggerFactory.getLogger(DataModelUtil.class);
    private static Gson gson = new Gson();
    private static final String QUERY_CONFIG_KEY = "ALGORITHM_IMPORT";
    /**
     * 获取算法描述信息
     * @param algoName
     * @return
     */
    public static AlgorithmModel getAlgorithmModel(String algoName){
        AlgorithmModel algoModel = null;
        JsonObject configuration = new JsonObject();
        JsonObject configurationValues = new JsonObject();
        String algorithmSubId = algoName.substring(algoName.lastIndexOf("-") +1 );
        long algorithmId = Long.valueOf(algorithmSubId);

        configuration.addProperty("algorithm", QUERY_CONFIG_KEY);
        configuration.addProperty("configurationKey", "algorithm");
        configurationValues.addProperty("algorithmId", algorithmId);
        configuration.add("configurationValues", configurationValues);
          //远程调用方式
//        JsonObject config = DataHolder.getInstance().getConfigurationService().queryConfiguration(QUERY_CONFIG_KEY, configuration);
        //调用本地服务方式
//        JsonObject config = DataHolder.getInstance().getConfigurationPackService().getConfiguration(configuration);
//        logger.info("AlgorithmModel :" + config);
//        if(config != null && config.get("data") != null && config.get("data").getAsJsonObject().get("data") != null){
//            JsonObject algoInfo = config.get("data").getAsJsonObject().get("data").getAsJsonObject();
//            algoModel = jsonToAlgorithmModel(algoInfo);
//        }
        return algoModel;
    }

    
    public static AlgorithmModel getAlgorithmModel(Object algoConfig){
        AlgorithmModel algoModel = null;
        JsonObject config = (JsonObject) algoConfig;
        logger.info("AlgorithmModel :" + config);
        if(config != null && config.get("data") != null && config.get("data").getAsJsonObject().get("data") != null){
            JsonObject algoInfo = config.get("data").getAsJsonObject().get("data").getAsJsonObject();
            algoModel = jsonToAlgorithmModel(algoInfo);
        }
        return algoModel;
    }

    /**
     * 获取segment数据
     * @param segmentName
     * @return
     */
    public static SegmentModel getSegmentModel(String segmentName){
        SegmentModel segmentModel = null;
        JsonObject configuration = new JsonObject();
        JsonObject configurationValues = new JsonObject();
        configuration.addProperty("algorithm", QUERY_CONFIG_KEY);
        configuration.addProperty("configurationKey", "segment");
        configurationValues.addProperty("segmentName", segmentName);
        configuration.add("configurationValues", configurationValues);
        // 远程调用方式
        //JsonObject config = DataHolder.getInstance().getConfigurationService().queryConfiguration(QUERY_CONFIG_KEY, configuration);

        // 调用本地服务方式
//        JsonObject config = DataHolder.getInstance().getConfigurationPackService().getConfiguration(configuration);
//        logger.info("getSegmentModel :" + config);
//        if(config != null && config.get("data") != null && config.get("data").getAsJsonObject().get("data") != null){
//            JsonObject segmentInfo = config.get("data").getAsJsonObject().get("data").getAsJsonObject();
//            segmentModel = gson.fromJson(segmentInfo,SegmentModel.class);
//        }
        return segmentModel;
    }


    /**
     * 将JSon数据转为 算法描述信息实体
     * @param data
     * @return
     */
    private static AlgorithmModel jsonToAlgorithmModel(JsonObject data){
        //TODO siddhi app 生成
        AlgorithmModel algorithmModel = gson.fromJson(data,AlgorithmModel.class);
        return algorithmModel;
    }

    /**
     * 从json文件读取算法配置信息
     * @param fileName
     * @return
     */
    public static JsonObject getConfiguration(String fileName){
        JsonObject jsonObject = null;
        // Path path = Paths.get(System.getProperty(ConfigProperties.PROP_KARAF_HOME));
        // Path configPath = Paths.get(path.toString(),"etc","jsons");
        // Path filePath = configPath.resolve(fileName);
        Path filePath = Paths.get(fileName);
        logger.info("-------------------------------------------------------------------------");
        logger.info((filePath.toString()));
        try {  
            String jsonContent = new String(Files.readAllBytes(filePath));  
            JsonParser jsonParser = new JsonParser();  
            JsonElement jsonElement = jsonParser.parse(jsonContent);  
            jsonObject = jsonElement.getAsJsonObject();    
        } catch (IOException e) {  
            e.printStackTrace();  
        }  

        return jsonObject;
    }


    /**
     * 获取解析的数据
     * @param retrunAttributes
     * @param object
     * @return
     */
    public static Object[] getExtractResult(List<Attribute> retrunAttributes,Object object){
        JsonObject configInfo = JsonObjectConvert.objectToJsonObject(object);
        JsonObject values = configInfo.get("configurationValues").getAsJsonObject();
        Object[] getConfiguration = getConfiguration(retrunAttributes,values);
        return getConfiguration;
    }
    /**
     * 构造返回参数
     * @param retrunAttributes
     * @param configInfo
     * @return
     */
    private static Object[] getConfiguration(List<Attribute> retrunAttributes,JsonObject configInfo){
        Object[] output = new Object[retrunAttributes.size()];
        if(configInfo != null){

            for (int i = 0; i < retrunAttributes.size(); i++) {
                String attributeName = retrunAttributes.get(i).getName();
                String attributeType = retrunAttributes.get(i).getType().name();
                if (attributeType.equals("STRING")) {
                    output[i] = (configInfo.get(attributeName).isJsonNull() ? null
                            : configInfo.get(attributeName).getAsString());
                }
                if (attributeType.equals("DOUBLE")) {
                    output[i] = (configInfo.get(attributeName).isJsonNull() ? null
                            : configInfo.get(attributeName).getAsDouble());
                }
                if (attributeType.equals("LONG")) {
                    output[i] = (configInfo.get(attributeName).isJsonNull() ? null
                            : configInfo.get(attributeName).getAsLong());
                }
                if (attributeType.equals("FLOAT")) {
                    output[i] = (configInfo.get(attributeName).isJsonNull() ? null
                            : configInfo.get(attributeName).getAsFloat());
                }
                if (attributeType.equals("INT")) {
                    output[i] = (configInfo.get(attributeName).isJsonNull() ? null
                            : configInfo.get(attributeName).getAsInt());
                }
                if (attributeType.equals("BOOL")) {
                    output[i] = (configInfo.get(attributeName).isJsonNull() ? null
                            : configInfo.get(attributeName).getAsBoolean());
                }
                if (attributeType.equals("OBJECT")) {
                    output[i] = (configInfo.get(attributeName).isJsonNull() ? null
                            : configInfo.get(attributeName).getAsJsonObject());
                }
            }
        }
        return output;
    }
}
