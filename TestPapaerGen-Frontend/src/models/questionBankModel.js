import * as requestService from '../services/requestServices';
import { checkCode, isArray } from '../utils/myUtils';
import { message } from 'antd';

export default {
  namespace: 'questionBank',
  state: {
    tableDataSource: [],
    eachChapterCount: null,
    eachScoreCount: null,
    loadError: null
  },
  reducers: {
    tableDataSource(state, {payload}) {
      return { ...state, tableDataSource: payload}
    },
    loadError(state, {payload}) {
      return { ...state, loadError: payload}
    },
    eachChapterCount(state, {payload}) {
      return { ...state, eachChapterCount: payload}
    },
    eachScoreCount(state, {payload}) {
      return { ...state, eachScoreCount: payload}
    }
  },
  effects: {
    *getQuestionBank({payload}, {call, put}) {
      try {
        const res = yield call(requestService.getQuestionBank);
        if(checkCode(res) && isArray(res.data)) {
          let tmpList = [];
          res.data.forEach((each, index) => {
            each.key = index;
            tmpList.push(each)
          });
          yield put({ type: 'tableDataSource', payload: tmpList });
          yield put({ type: 'loadError', payload: null });
          message.success("获取题库成功", 1)
        } else if (res && res.code !== 200 && res.code !== 403) {
          yield put({ type: 'loadError', payload: res.msg || '题库加载失败' });
        }
      } catch (e) {
        yield put({ type: 'loadError', payload: '题库加载失败，请检查后端服务是否可用' });
      }
    },
    *deleteSingleQuestionBank({payload}, {call, put}) {
      try {
        const res = yield call(requestService.deleteSingleQuestionBank, payload);
        if (checkCode(res)) {
          message.success("删除成功", 1)
        }
      } catch (e) {
        console.log(e)
      }
    },

    // 统计概览
    *getEachChapterCount({payload}, {call, put}) {
      try {
        const res = yield call(requestService.getEachChapterCount);
        if (checkCode(res) && isArray(res.data)) {
          yield put({ type: 'eachChapterCount', payload: res.data });
        }
      } catch (e) {
        console.log(e)
      }
    },
    *getEachScoreCount({payload}, {call, put}) {
      try {
        const res = yield call(requestService.getEachScoreCount);
        if (checkCode(res) && isArray(res.data)) {
          yield put({ type: 'eachScoreCount', payload: res.data });
        }
      } catch (e) {
        console.log(e)
      }
    }
  },
  subscriptions: {}
}
