package com.omron.gc.siddhi.extension.smile.model;

import java.io.Serializable;

public class SegmentModel implements Serializable{


    private long id;
    private String name;
    private String isWindow;
    private String windowType;
    private String conditionType;
    private String windowFlag;
    private String length;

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

    public String getIsWindow() {
        return isWindow;
    }

    public void setIsWindow(String isWindow) {
        this.isWindow = isWindow;
    }

    public String getWindowType() {
        return windowType;
    }

    public void setWindowType(String windowType) {
        this.windowType = windowType;
    }

    public String getConditionType() {
        return conditionType;
    }

    public void setConditionType(String conditionType) {
        this.conditionType = conditionType;
    }

    public String getWindowFlag() {
        return windowFlag;
    }

    public void setWindowFlag(String windowFlag) {
        this.windowFlag = windowFlag;
    }

    public String getLength() {
        return length;
    }

    public void setLength(String length) {
        this.length = length;
    }

    @Override
    public String toString() {
        return "SegmentModel{" + super.toString() +
                ", id = " + id +
                ", name = " + name +
                ", isWindow = " + isWindow +
                ", windowType = " + windowType +
                ", conditionType = " + conditionType +
                ", windowFlag = " + windowFlag +
                ", length = " + length +
                '}';
    }
}
