import tokens from '../../theme';
import React from 'react';
import { connect, history } from 'umi';
import moment from 'moment';
import { Badge, Button, Input, message, PageHeader, Popconfirm, Select, Tag } from 'antd';
import { DataTable as Table } from '../../components/platform';
import Highlighter from 'react-highlight-words';
import { FileAddOutlined, SearchOutlined, PieChartOutlined, ThunderboltOutlined, ApiOutlined } from '@ant-design/icons';
import style from './index.less';
import { checkCode, delay } from '../../utils/myUtils';
import * as requestService from '../../services/requestServices';
import RenderDrawer from './renderDrawer';
import OverViewModal from './overViewModal';
import AiAnalysisModal from '../../components/AiAnalysisModal';
import AiBatchResultModal from '../../components/AiBatchResultModal';
import AiConfigModal from '../../components/AiConfigModal';


const renderTopicType = text => {
  switch (text) {
    case '填空题':
      return <Tag color='blue'>{text}</Tag>;
    case '选择题':
      return <Tag color='volcano'>{text}</Tag>;
    case '判断题':
      return <Tag color='purple'>{text}</Tag>;
    case '程序设计题':
      return <Tag color='green'>{text}</Tag>;
    case '程序阅读题':
      return <Tag color='cyan'>{text}</Tag>;
  }
};


class QuestionBank extends React.Component {
  constructor(props) {
    super(props);
    this.state = {
      columnTitle: ['#', '题目', '题目类型', '分值', '答案', '解析状态', '大知识点', '小知识点', '大章节', '小章节', '操作', '难度', '更新时间'],
      visibleColumn: ['#', '题目', '题目类型', '分值', '答案', '解析状态', '大知识点', '小知识点', '大章节', '小章节', '操作', '难度', '更新时间'],
      defaultColumns: [
        {
          title: '#',
          dataIndex: 'key',
          key: 'key',
          className: style.column_small_text,
          width: 55
        },
        {
          title: '题目',
          dataIndex: 'topic',
          key: 'topic',
          width: 400,
          ...this.getColumnSearchProps('topic'),
          className: style.column_small_text,
        },
        {
          title: '题目类型',
          dataIndex: 'topic_type',
          key: 'topic_type',
          className: style.column_small_text,
          width: 100,
          render: (text) => renderTopicType(text),
          filters: [
            {
              text: '填空题',
              value: '填空题',
            },
            {
              text: '选择题',
              value: '选择题',
            },
            {
              text: '判断题',
              value: '判断题',
            },
            {
              text: '程序设计题',
              value: '程序设计题',
            },
            {
              text: '程序阅读题',
              value: '程序阅读题',
            },
          ],
          filterMultiple: true,
          onFilter: (value, record) => record?.topic_type?.indexOf(value) === 0,
        },
        {
          title: '分值',
          dataIndex: 'score',
          key: 'score',
          className: style.column_small_text,
          width: 85,
          render: (text) => <Tag>{text}分</Tag>,
          sorter: (a, b) => a.score - b.score,
          sortDirections: ['descend', 'ascend'],
        },
        {
          title: '答案',
          dataIndex: 'answer',
          key: 'answer',
          width: 180,
          className: style.column_small_text,
          ...this.getColumnSearchProps('answer'),
        },
        {
          title: '解析状态',
          dataIndex: 'analysis_status',
          key: 'analysis_status',
          width: 90,
          className: style.column_small_text,
          render: (text) => text === 1 ?
            <Tag color='green'>已解析</Tag> :
            <Tag>无解析</Tag>,
          filters: [
            {
              text: '已解析',
              value: 1,
            },
            {
              text: '无解析',
              value: 0,
            },
          ],
          filterMultiple: false,
          onFilter: (value, record) => record.analysis_status === value,
        },
        {
          title: '大知识点',
          dataIndex: 'label_1',
          key: 'label_1',
          width: 130,
          className: style.column_small_text,
          render: (text) => <Tag>{text}</Tag>
        },
        {
          title: '小知识点',
          dataIndex: 'label_2',
          key: 'label_2',
          width: 130,
          className: style.column_small_text,
          render: (text) => <Tag>{text}</Tag>,
        },
        {
          title: '大章节',
          dataIndex: 'chapter_1',
          key: 'chapter_1',
          className: style.column_small_text,
          width: 80,
        },
        {
          title: '小章节',
          dataIndex: 'chapter_2',
          key: 'chapter_2',
          className: style.column_small_text,
          width: 80,
        },
        {
          title: '操作',
          key: 'action',
          width: 230,
          className: style.column_small_text,
          render: (record) => (
            <div>
              {
                this.isInclude(record) ?
                  <Button type='link' onClick={this.handleRemoveTestPaperGenList.bind(this, record)}>移出</Button> :
                  <Button type='link' onClick={this.handleAddTestPaperGenList.bind(this, record)}>选择!</Button>
              }
              <Button type='link' onClick={this.handleEditTopic.bind(this, record)} disabled={this.isInclude(record)}>编辑</Button>
              <Button type='link' onClick={this.handleShowAnalysis.bind(this, record)}>解析</Button>
              <Popconfirm title={`你确定要删除该条题目吗？`}
                          onConfirm={this.handleDeleteTopic.bind(this, record)}
                          okText="确定"
                          okButtonProps={{ danger: true }}
                          cancelText="取消"
                          placement="rightBottom"
                          disabled={this.isInclude(record)}
              >
                <Button type='link' disabled={this.isInclude(record)} danger>删除</Button>
              </Popconfirm>
            </div>
          ),
        },
        {
          title: '难度',
          dataIndex: 'difficulty',
          key: 'difficulty',
          className: style.column_small_text,
          width: 80,
          sorter: (a, b) => a.difficulty - b.difficulty,
          sortDirections: ['descend', 'ascend'],
        },
        {
          title: '更新时间',
          dataIndex: 'update_time',
          key: 'update_time',
          className: style.column_small_text,
          width: 180,
          render: (text) => moment(text).format('YYYY-MM-DD HH:mm:ss'),
          sorter: (a, b) => a.update_time - b.update_time,
          sortDirections: ['descend', 'ascend'],
        },
      ],
      columns: [],
      isLoading: false,
      isDrawerVisible: false,
      modalVisible: false,
      // AI 解析弹窗状态
      analysisVisible: false,
      currentAnalysisQuestion: null,
      // AI 批量生成解析状态
      batchVisible: false,
      batchResults: null,
      batchLoading: false,
      selectedRowKeys: [],
      // AI 配置弹窗（仅管理员可见）
      aiConfigVisible: false
    };
  }

  // handler
  showDrawer = () => {
    this.setState({
      isDrawerVisible: true,
    });
  };
  hideDrawer = () => {
    this.setState({
      isDrawerVisible: false,
    });
  };

  showModal = () => {
    this.setState({modalVisible: true})
  };
  hideModal = () => {
    this.setState({modalVisible: false})
  };

  handleAddTestPaperGenList = async record => {
    await this.props.dispatch({ type: 'questionGenerator/addTestPaperGenList', payload: record });
  };
  handleRemoveTestPaperGenList = async record => {
    await this.props.dispatch({ type: 'questionGenerator/removeTestPaperGenList', payload: record });
  };
  handleEditTopic = async record => {
    history.push(`/questionEdit?questionBankId=${record.id}`);
  };
  handleDeleteTopic = async record => {
    await this.setState({ isLoading: true });
    await this.props.dispatch({ type: 'questionBank/deleteSingleQuestionBank', payload: { id: record.id } });
    await this.props.dispatch({ type: 'questionBank/getQuestionBank' });
    await this.setState({ isLoading: false });
  };

  // AI 解析
  handleShowAnalysis = record => {
    this.setState({ analysisVisible: true, currentAnalysisQuestion: record });
  };
  handleHideAnalysis = () => {
    this.setState({ analysisVisible: false });
  };
  // 生成成功后：既更新弹窗内的题目数据，也刷新题库列表同步解析状态列
  handleAnalysisGenerated = (updated) => {
    if (updated) {
      this.setState({ currentAnalysisQuestion: updated });
    }
    this.props.dispatch({ type: 'questionBank/getQuestionBank' });
  };

  // 批量生成解析：多选题目 -> 调用已就绪的 batchGenerate 接口 -> 展示逐题结果
  handleSelectChange = (selectedRowKeys) => {
    this.setState({ selectedRowKeys });
  };

  handleBatchGenerate = async () => {
    const questionIds = this.state.selectedRowKeys
      .map(key => {
        const record = this.props.tableDataSource.find(item => item.key === key);
        return record ? record.id : null;
      })
      .filter(id => id !== null);
    if (questionIds.length === 0) {
      message.warning('请先勾选需要生成解析的题目');
      return;
    }
    this.setState({ batchLoading: true });
    try {
      const res = await requestService.batchGenerateAnalysis({ questionIds });
      if (checkCode(res)) {
        this.setState({ batchResults: res.data, batchVisible: true });
        // 生成后刷新列表，同步解析状态列
        this.props.dispatch({ type: 'questionBank/getQuestionBank' });
      } else {
        message.error(res.msg || '批量生成失败');
      }
    } catch (e) {
      console.log(e);
      message.error('批量生成失败，请检查网络或 AI 配置');
    } finally {
      this.setState({ batchLoading: false, selectedRowKeys: [] });
    }
  };

  handleBatchClose = () => {
    this.setState({ batchVisible: false });
  };

  // table 的列隐藏
  handleColumnVisible = value => {
    let newColumn = [];
    this.state.defaultColumns.forEach(item => {
      if (value.includes(item.title)) {
        newColumn.push(item);
      }
    });
    this.setState({ columns: newColumn });
  };

  // calc
  // 判断record是否在this.props.testPaperGenList中
  isInclude = record => {
    console.log(record)
    for (let i = 0; i < this.props.testPaperGenList.length; i++) {
      const item = this.props.testPaperGenList[i]
      if (item.id === record.id) return true
    }
    // return this.props.testPaperGenList.includes(record);
  };

  // table 的 search filter功能
  getColumnSearchProps = dataIndex => ({
    filterDropdown: ({ setSelectedKeys, selectedKeys, confirm, clearFilters }) => (
      <div style={{ padding: 'var(--spaceSm)' }}>
        <Input
          ref={node => {
            this.searchInput = node;
          }}
          placeholder={`搜索 ${dataIndex}`}
          value={selectedKeys[0]}
          onChange={e => setSelectedKeys(e.target.value ? [e.target.value] : [])}
          onPressEnter={() => this.handleSearch(selectedKeys, confirm, dataIndex)}
          style={{ width: 188, marginBottom: 'var(--spaceSm)', display: 'block' }}
        />
        <Button
          type="primary"
          onClick={() => this.handleSearch(selectedKeys, confirm, dataIndex)}
          icon={<SearchOutlined/>}
          size="small"
          style={{ width: 90, marginRight: 'var(--spaceSm)' }}
        >
          确定
        </Button>
        <Button onClick={() => this.handleReset(clearFilters)} size="small" style={{ width: 90 }}>
          清空键入
        </Button>
      </div>
    ),
    // 配置表格上filter按钮的样式
    filterIcon: filtered => <SearchOutlined style={{ color: filtered ? tokens.primary : undefined }}/>,
    // 配置搜索规则，value传入
    onFilter: (value, record) =>
      record[dataIndex]
        ?.toString()
        .toLowerCase()
        .includes(value.toLowerCase()),

    onFilterDropdownVisibleChange: visible => {
      if (visible) {
        setTimeout(() => this.searchInput.select());
      }
    },

    render: text =>
      this.state.searchedColumn === dataIndex ? (
        <Highlighter
          highlightStyle={{ backgroundColor: tokens.accent, padding: 0 }}
          searchWords={[this.state.searchText]}
          autoEscape
          textToHighlight={text.toString()}
        />
      ) : (
        text
      ),
  });
  handleSearch = (selectedKeys, confirm, dataIndex) => {
    confirm();
    this.setState({
      searchText: selectedKeys[0],
      searchedColumn: dataIndex,
    });
  };
  handleReset = clearFilters => {
    clearFilters();
    this.setState({ searchText: '' });
  };

  // table 的行样式随着选中状态变化
  rowClassName = (record) => {
    if (this.isInclude(record)) {
      return style.tableRow_selected;
    } else {
      return style.tableRow;
    }
  };
  // table 的点击事件
  onRowClick = record => {
    if (this.props.testPaperGenList.includes(record)) {
      this.handleRemoveTestPaperGenList(record);
    } else {
      this.handleAddTestPaperGenList(record);
    }
  };

  initData = async () => {
    await this.setState({ isLoading: true });
    await this.setState({ columns: this.state.defaultColumns });
    await this.props.dispatch({ type: 'questionBank/getQuestionBank' });
    await delay(200);
    await this.setState({ isLoading: false });
  };

  componentDidMount() {
    this.initData().then(null);
  }

  render() {

    const renderTable = () => {
      return <div className={style.table_wrapper}>
        <Table columns={this.state.columns}
               dataSource={this.props.tableDataSource}
               loading={this.state.isLoading}
               scroll={{ x: 'max-content' }}
               rowClassName={this.rowClassName}
               rowSelection={{
                 selectedRowKeys: this.state.selectedRowKeys,
                 onChange: this.handleSelectChange,
               }}
        />
        <span style={{color: tokens.muted, fontSize: "0.8em"}}>控制表格显示的字段</span>
        <Select
          mode="multiple"
          style={{ width: '80%', margin: "20px auto 80px auto" }}
          placeholder="Please select"
          defaultValue={this.state.columnTitle}
          onChange={this.handleColumnVisible}
        >
          {
            this.state.columnTitle.map((item, index) => <Select.Option key={index} value={item}>{item}</Select.Option>)
          }
        </Select>
      </div>;
    };

    return <div>
      {/*标题栏*/}
      <PageHeader title={"题库管理（当前共" + this.props.tableDataSource.length + '题）'}
                  subTitle={'查看所有试题库，支持增删改查'}
                  extra={[
                    <span key="leftTop0">
                      <Button onClick={this.showModal} icon={<PieChartOutlined />} type="primary">概览功能</Button>
                    </span>,
                    this.props.user_role === 'admin' ?
                      <span style={{ margin: '0 15px' }} key="leftTopAiConfig">
                        <Button onClick={() => this.setState({ aiConfigVisible: true })} icon={<ApiOutlined />}>AI 配置</Button>
                      </span> : null,
                    <span style={{ margin: '0 15px' }} key="leftTopBatch">
                      <Badge count={this.state.selectedRowKeys.length}>
                        <Button onClick={this.handleBatchGenerate}
                                icon={<ThunderboltOutlined />}
                                loading={this.state.batchLoading}
                                disabled={this.state.selectedRowKeys.length === 0}
                        >批量生成解析</Button>
                      </Badge>
                    </span>,
                    <span style={{ margin: '0 15px' }} key="leftTop1">
                      <Badge count={this.props.testPaperGenList.length}>
                        <Button onClick={this.showDrawer} icon={<FileAddOutlined/>} type="primary" id='leftTop1'>已手动选择的题目</Button>
                      </Badge>
                    </span>,
                    <span key="leftTop2">
                      <Button onClick={() => {
                        history.push('/questionEdit');
                      }} icon={<FileAddOutlined />} type="primary">添加题目</Button>
                    </span>,
                  ]}
      />
      {/*已手动选择的题目*/}
      <RenderDrawer show={this.state.isDrawerVisible} hide={this.hideDrawer} />
      {/*概览界面*/}
      <OverViewModal visible={this.state.modalVisible} hide={this.hideModal} dataSource={this.props.tableDataSource} eachChapterCount={this.props.eachChapterCount} />
      {/*AI 解析弹窗*/}
      <AiAnalysisModal
        visible={this.state.analysisVisible}
        question={this.state.currentAnalysisQuestion}
        onCancel={this.handleHideAnalysis}
        onGenerated={this.handleAnalysisGenerated}
      />
      {/*AI 批量解析结果弹窗*/}
      <AiBatchResultModal
        visible={this.state.batchVisible}
        results={this.state.batchResults}
        onCancel={this.handleBatchClose}
      />
      {/*AI 运行时配置弹窗（管理员）*/}
      <AiConfigModal
        visible={this.state.aiConfigVisible}
        onCancel={() => this.setState({ aiConfigVisible: false })}
      />
      {/*题库表格*/}
      {
        renderTable()
      }
    </div>;
  }
}

function mapStateToProps({ questionBank, questionGenerator, loginModel }) {
  const { tableDataSource, eachChapterCount } = questionBank;
  const { testPaperGenList } = questionGenerator;
  const { user_role } = loginModel;
  return { tableDataSource, eachChapterCount, testPaperGenList, user_role };
}

export default connect(mapStateToProps)(QuestionBank);
