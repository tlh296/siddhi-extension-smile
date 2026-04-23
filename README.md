# omron-siddhi-extension-smile

Omron Siddhi Extension for SMILE Algorithm Integration

## 概述

本项目是欧姆龙针对 Siddhi 复杂事件处理引擎开发的自定义扩展插件，集成了 SMILE 算法库。提供以下核心功能：

1. **smile:execute** - 执行 SMILE 算法（如 PCA、聚类等）
2. **smile:fieldExtractor** - 从算法结果对象中提取指定字段
3. **smile:modelPredict** - 调用模型对象的预测/转换方法 ⭐ NEW


**主要特性：**
- ✅ 支持smile算法调用
- ✅ 从任意 Java 对象中提取字段
- ✅ 支持 getter 方法和直接字段访问
- ✅ 支持嵌套字段（如 `model.field.subField`）
- ✅ 同时提取多个字段
- ✅ Null 安全处理
- ✅ 调用训练好的模型进行预测或转换 ⭐

当你使用 `smile:execute` 执行算法后，可以使用此扩展从返回的对象中提取特定字段，或使用 `smile:modelPredict` 调用模型方法进行预测。

**快速示例：**

### 字段提取
``siddhi
    define stream InputStream (data string);
    @info(name = 'pca-query')
    from InputStream#smile:execute("PCA.json", data)#smile:fieldExtractor(pca, 'mu', 'proportion', 'eigvectors') 
    select mu, proportion, eigvectors
    insert into OutputStream;
```

### 模型预测 ⭐ NEW

```siddhi
-- 使用模型对象
define stream InputStream (pcaModel object, newData double[]);
@info(name = 'pca-transform')
from InputStream#smile:modelPredict(pcaModel, 'apply', newData)
select predictedValue
insert into OutputStream;

-- 使用文件路径（自动缓存）
define stream InputStream2 (newData string);
@info(name = 'pca-from-file')
from InputStream2#smile:modelPredict('/models/pca.model', 'apply', '[1.0, 2.0, 3.0]')
select predictedValue
insert into OutputStream;

-- 多参数调用
define stream InputStream3 (param1 double, param2 int, param3 string);
@info(name = 'multi-params')
from InputStream3#smile:modelPredict(model, 'customMethod', param1, param2, param3)
select predictedValue
insert into OutputStream;
```

## 项目结构

```
omron-siddhi-extension-smile/
├── components/
│   └── com.omron.gc.siddhi.extension.smile/
│       ├── src/main/java/.../smile/
│       │   ├── SmileStreamProcessorExtension.java      # smile:execute 扩展
│       │   ├── FieldExtractorStreamProcessorExtension.java  # smile:fieldExtractor 扩展 ⭐
│       │   ├── model/                                   # 数据模型
│       │   └── utils/                                   # 工具类
│       └── src/test/java/smile/
│           ├── AlgorithmLocalTest.java                  # 算法测试
│           └── FieldExtractorTest.java                  # 字段提取器测试 ⭐
├── features/                                            # OSGi 特性打包
├── FIELD_EXTRACTOR_SUMMARY.md                           # 开发总结 ⭐
└── README.md
```

## 编译和构建

```bash
mvn clean install
```


## 部署

1. 将生成的 jar 包复制到 Siddhi 运行环境的 `lib` 或 `extensions` 目录
2. 重启 Siddhi 服务
3. 在 Siddhi 应用中使用扩展：
   - `#smile:execute(...)` - 执行算法
   - `#smile:fieldExtractor(...)` - 提取字段 

## 技术栈

- **Siddhi**: v5.1.25
- **SMILE**: v3.1.1
- **Jackson**: v2.14.0
- **Java**: JDK 8+
- **Maven**: 3.x


### 核心扩展
- `SmileStreamProcessorExtension` - 算法执行扩展
- `FieldExtractorStreamProcessorExtension` - 字段提取扩展 ⭐



**最后更新**: 2026-04-21  
**版本**:v1.0.0
