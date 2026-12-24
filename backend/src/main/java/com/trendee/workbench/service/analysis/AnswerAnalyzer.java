package com.trendee.workbench.service.analysis;

import com.trendee.workbench.model.AnalysisDraft;
import com.trendee.workbench.model.AnalysisInput;
import com.trendee.workbench.model.AnalysisMode;

// Mock/Live 共用接口；mode/modelName 会写进 job 和分析结果，用于区分数据来源。
public interface AnswerAnalyzer {

    AnalysisMode mode();

    String modelName();

    AnalysisDraft analyze(AnalysisInput input);
}
