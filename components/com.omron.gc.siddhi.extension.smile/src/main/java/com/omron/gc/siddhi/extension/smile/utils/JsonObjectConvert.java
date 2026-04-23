package com.omron.gc.siddhi.extension.smile.utils;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Iterator;
import java.util.Map;

public class JsonObjectConvert {


    /**
     * 将object 转换为 ：jsonObject
     * @param object
     * @return
     */
    public static JsonObject objectToJsonObject(Object object) {
        Gson gson = new Gson();
        String gsonString = gson.toJson(object);
        return gson.fromJson(gsonString, JsonObject.class);
    }


    /**
     * 将 fromData中得内容添加到toData中
     * @param fromData
     * @param toData
     * @return
     */
    public static void copyTo(JsonObject fromData,JsonObject toData){
        Iterator var2 = fromData.entrySet().iterator();
        while(var2.hasNext()) {
            Map.Entry<String, JsonElement> entry = (Map.Entry)var2.next();
            toData.add(entry.getKey(), entry.getValue());
        }
    }
}
