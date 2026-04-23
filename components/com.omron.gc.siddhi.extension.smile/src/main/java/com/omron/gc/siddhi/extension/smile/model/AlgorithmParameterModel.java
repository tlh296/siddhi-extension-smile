package com.omron.gc.siddhi.extension.smile.model;

import java.io.Serializable;

public class AlgorithmParameterModel implements Serializable{

    private long id;
    private String name;
    private String type;
    private int index;
    private String invokeType;
    private String defaultValue;



    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = index;
    }

    public String getInvokeType() {
        return invokeType;
    }

    public void setInvokeType(String invokeType) {
        this.invokeType = invokeType;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(String defaultValue) {
        this.defaultValue = defaultValue;
    }


    @Override
    public String toString() {
        return "AlgorithmParametersModel{" + super.toString() +
                ", id = " + id +
                ", name = " + name +
                ", type = " + type +
                ", index = " + index +
                ", invokeType = " + invokeType +
                ", defaultValue = " + defaultValue +
                '}';
    }
}
