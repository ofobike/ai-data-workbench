package com.trendee.workbench.service.analysis;

import com.trendee.workbench.model.AnalysisDraft;
import com.trendee.workbench.model.AnalysisInput;
import com.trendee.workbench.model.AnalysisMode;

/**
 * AI 回答分析器抽象：Mock 与 Live 实现同一输出结构，调用方只依赖该接口。
 * mode() 用于 job/结果落库标识，modelName() 用于溯源本次解析使用的模型。
 */
public interface AnswerAnalyzer {

    AnalysisMode mode();

    String modelName();

    AnalysisDraft analyze(AnalysisInput input);
}
