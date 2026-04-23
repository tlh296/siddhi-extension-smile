package com.omron.gc.siddhi.extension.smile.model;

import java.io.Serializable;

public class AlgorithmModel implements Serializable{

    private long id;
    private String name;
    private String description;
    private String jarFileName;
    private String methodName;
    private String className;
    private String jarFileType;
    private AlgorithmReturnTypeModel returnType;
    private AlgorithmExtensionModel extension;
    private AlgorithmParameterModel[] parameters;
    private AlgorithmOutputModel[] outputs;
    private AlgorithmStreamModel inputStream;
    private AlgorithmStreamModel outputStream;
    private String fullMethodName;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getJarFileName() {
        return jarFileName;
    }

    public void setJarFileName(String jarFileName) {
        this.jarFileName = jarFileName;
    }

    public String getMethodName() {
        return methodName;
    }

    public void setMethodName(String methodName) {
        this.methodName = methodName;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getJarFileType() {
        return jarFileType;
    }

    public void setJarFileType(String jarFileType) {
        this.jarFileType = jarFileType;
    }

    public AlgorithmReturnTypeModel getReturnType() {
        return returnType;
    }

    public void setReturnType(AlgorithmReturnTypeModel returnType) {
        this.returnType = returnType;
    }

    public AlgorithmStreamModel getInputStream() {
        return inputStream;
    }

    public void setInputStream(AlgorithmStreamModel inputStream) {
        this.inputStream = inputStream;
    }

    public AlgorithmStreamModel getOutputStream() {
        return outputStream;
    }

    public void setOutputStream(AlgorithmStreamModel outputStream) {
        this.outputStream = outputStream;
    }

    public AlgorithmExtensionModel getExtension() {
        return extension;
    }

    public void setExtension(AlgorithmExtensionModel extension) {
        this.extension = extension;
    }

    public AlgorithmParameterModel[] getParameters() {
        return parameters;
    }

    public void setParameters(AlgorithmParameterModel[] parameters) {
        this.parameters = parameters;
    }

    public AlgorithmOutputModel[] getOutputs() {
        return outputs;
    }

    public void setOutputs(AlgorithmOutputModel[] outputs) {
        this.outputs = outputs;
    }



    /**
     * 根据索引获取 AlgorithmParameterModel
     * @param index
     * @return
     */
    public AlgorithmParameterModel getParameterModelByIndex(int index){
        for(AlgorithmParameterModel p:parameters){
            if(p.getIndex() == index){
                return p;
            }
        }
        return null;
    }

    /**
     * 根据索引获取 AlgorithmOutputModel
     * @param index
     * @return
     */
    public AlgorithmOutputModel getOutputModelByIndex(int index){
        for(AlgorithmOutputModel out:outputs){
            if(out.getIndex() == index){
                return out;
            }
        }
        return null;
    }

    public String getFullMethodName() {
        return fullMethodName;
    }

    public void setFullMethodName(String fullMethodName) {
        this.fullMethodName = fullMethodName;
    }

    @Override
    public String toString() {
        return "AlgorithmModel{" + super.toString() +
                ", id = " + id +
                ", name = " + name +
                ", description = " + description +
                ", jarFileName = " + jarFileName +
                ", methodName = " + methodName +
                ", className = " + className +
                ", jarFileType = " + jarFileType +
                ", returnType = " + returnType +
                ", extension = " + extension +
                ", parameters = " + parameters +
                ", outputs = " + outputs +
                ", inputStream = " + inputStream +
                ", outputStream = " + outputStream +
                ", fullMethodName = " + fullMethodName +
                '}';
    }

}
