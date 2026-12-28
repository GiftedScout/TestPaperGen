import React from 'react';
import { connect } from 'umi';
import { Button, Form, Input, InputNumber, Select } from 'antd';
import { HistoryOutlined } from '@ant-design/icons';
import * as myUtils from '../../utils/myUtils';
import { delay } from '../../utils/myUtils';
import style from './index.less';
import DataState from '../../components/DataState';
import PageHead from '../../components/PageHead';
import MainTable from './mainTable';
import ReportDrawer from './reportDrawer';


class QuestionGenHistory extends React.Component {
  constructor(props) {
    super(props);
    this.state = {
      isReportDrawerVisible: false,
      isLoading: true,
      loadError: null,
    }
  }

  // handler
  showReportDrawer = async uid => {
    this.props.dispatch({type: 'questionGenHistory/getQuestionGenHistoriesByTestPaperUid', payload: {test_paper_uid: uid}});
    this.setState({ isReportDrawerVisible: true })
  };
  hideReportDrawer = () => {
    this.setState({ isReportDrawerVisible: false })
  };

  loadList = () => {
    this.setState({ isLoading: true, loadError: null });
    Promise.resolve(this.props.dispatch({ type: 'questionGenHistory/getAllTestPaperGenHistory' }))
      .then(() => this.setState({ isLoading: false }))
      .catch(e => this.setState({ isLoading: false, loadError: (e && e.message) || '出题历史加载失败' }));
  };

  componentDidMount() {
    this.loadList();
  }

  render() {

    return (
      <div>
        <PageHead title={'出题历史'} subTitle={'支持查看出题历史和试卷报告'} />
        <div style={{margin: "0 auto"}}>
          <DataState
            loading={this.state.isLoading}
            error={this.state.loadError}
            empty={!this.state.isLoading && !this.state.loadError && this.props.testPaperGenHistories.length === 0}
            emptyText="还没有出题记录，先到「组卷」页生成一份试卷"
            onRetry={this.loadList}
          >
            <MainTable dataSource={this.props.testPaperGenHistories}
                       dispatch={this.props.dispatch}
                       showReportDrawer={this.showReportDrawer}
                       username={this.props.username}
                       loading={this.state.isLoading}
            />
          </DataState>
        </div>
        <ReportDrawer visible={this.state.isReportDrawerVisible}
                      close={this.hideReportDrawer}
                      destroyOnClose={true}
        />
      </div>
    )
  }
}

function mapStateToProps({ questionGenHistory, loginModel }) {
  const { testPaperGenHistories } = questionGenHistory;
  const { username } = loginModel;
  return { testPaperGenHistories, username }
}

export default connect(mapStateToProps)(QuestionGenHistory);
