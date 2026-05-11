let qpsChart = null;
let successChart = null;

function initCharts() {
    qpsChart = echarts.init(document.getElementById('qpsChart'));
    successChart = echarts.init(document.getElementById('successChart'));

    const qpsOption = {
        backgroundColor: 'transparent',
        tooltip: {
            trigger: 'axis',
            backgroundColor: 'rgba(0, 0, 0, 0.8)',
            borderColor: '#00d4ff',
            borderWidth: 1,
            textStyle: { color: '#fff' }
        },
        grid: {
            left: '3%',
            right: '4%',
            bottom: '3%',
            top: '10%',
            containLabel: true
        },
        xAxis: {
            type: 'category',
            boundaryGap: false,
            data: [],
            axisLine: { lineStyle: { color: '#00d4ff' } },
            axisLabel: { color: '#aaa' }
        },
        yAxis: {
            type: 'value',
            name: 'QPS',
            axisLine: { lineStyle: { color: '#00d4ff' } },
            axisLabel: { color: '#aaa' },
            splitLine: { lineStyle: { color: 'rgba(0, 212, 255, 0.1)' } }
        },
        series: [{
            name: 'QPS',
            type: 'line',
            smooth: true,
            symbol: 'circle',
            symbolSize: 8,
            data: [],
            lineStyle: {
                color: '#00d4ff',
                width: 3,
                shadowColor: 'rgba(0, 212, 255, 0.5)',
                shadowBlur: 10
            },
            itemStyle: {
                color: '#00d4ff',
                borderColor: '#fff',
                borderWidth: 2
            },
            areaStyle: {
                color: {
                    type: 'linear',
                    x: 0, y: 0, x2: 0, y2: 1,
                    colorStops: [
                        { offset: 0, color: 'rgba(0, 212, 255, 0.3)' },
                        { offset: 1, color: 'rgba(0, 212, 255, 0.05)' }
                    ]
                }
            }
        }]
    };

    const successOption = {
        backgroundColor: 'transparent',
        tooltip: {
            trigger: 'item',
            backgroundColor: 'rgba(0, 0, 0, 0.8)',
            borderColor: '#00d4ff',
            borderWidth: 1,
            textStyle: { color: '#fff' }
        },
        legend: {
            orient: 'vertical',
            left: 'left',
            textStyle: { color: '#aaa' }
        },
        series: [{
            name: '请求统计',
            type: 'pie',
            radius: ['40%', '70%'],
            avoidLabelOverlap: false,
            itemStyle: {
                borderRadius: 10,
                borderColor: '#0f2027',
                borderWidth: 2
            },
            label: {
                show: true,
                color: '#fff',
                formatter: '{b}: {c} ({d}%)'
            },
            emphasis: {
                label: {
                    show: true,
                    fontSize: 20,
                    fontWeight: 'bold'
                }
            },
            data: [
                { value: 0, name: '成功请求', itemStyle: { color: '#00ff88' } },
                { value: 0, name: '失败请求', itemStyle: { color: '#ff4444' } }
            ]
        }]
    };

    qpsChart.setOption(qpsOption);
    successChart.setOption(successOption);
}

function updateMetrics(data) {
    const metrics = data.metrics || data;
    
    animateNumber('currentQps', metrics.currentQps || 0);
    animateNumber('onlineUsers', metrics.onlineUsers || 0);
    animateNumber('totalRequests', metrics.totalRequests || 0);
    
    const successRate = metrics.successRate || 0;
    document.getElementById('successRate').innerHTML = 
        `${successRate.toFixed(2)}<span class="metric-unit">%</span>`;
}

function animateNumber(elementId, targetValue) {
    const element = document.getElementById(elementId);
    const currentText = element.textContent.replace(/[^\d]/g, '');
    const currentValue = parseInt(currentText) || 0;
    
    if (currentValue === targetValue) return;
    
    const duration = 1000;
    const steps = 20;
    const stepValue = (targetValue - currentValue) / steps;
    const stepDuration = duration / steps;
    
    let step = 0;
    const timer = setInterval(() => {
        step++;
        const value = Math.round(currentValue + stepValue * step);
        const unit = element.querySelector('.metric-unit');
        const unitText = unit ? unit.outerHTML : '';
        element.innerHTML = value + unitText;
        
        if (step >= steps) {
            clearInterval(timer);
            element.innerHTML = targetValue + unitText;
        }
    }, stepDuration);
}

function updateQPSChart(data) {
    const history = data.qpsHistory || data;
    if (!history || history.length === 0) {
        console.log('QPS历史数据为空');
        return;
    }
    
    const times = history.map(item => {
        const date = new Date(item.time);
        return date.getHours().toString().padStart(2, '0') + ':' + 
               date.getMinutes().toString().padStart(2, '0');
    });
    const qpsValues = history.map(item => item.qps || 0);
    
    console.log('更新QPS图表:', times, qpsValues);
    
    if (qpsChart) {
        qpsChart.setOption({
            xAxis: { data: times },
            series: [{ data: qpsValues }]
        });
    }
}

function updateSuccessChart(data) {
    const metrics = data.metrics || data;
    const totalSuccess = metrics.totalSuccess || 0;
    const totalFail = metrics.totalFail || 0;
    
    successChart.setOption({
        series: [{
            data: [
                { value: totalSuccess, name: '成功请求' },
                { value: totalFail, name: '失败请求' }
            ]
        }]
    });
}

function updateHealthStatus(data) {
    const health = data.health || data;
    
    updateHealthItem('redisHealth', health.redis);
    updateHealthItem('mysqlHealth', health.mysql);
    updateHealthItem('rabbitmqHealth', health.rabbitmq);
}

function updateHealthItem(elementId, status) {
    const element = document.getElementById(elementId);
    const isHealthy = status === 'healthy';
    
    element.className = isHealthy ? 'health-item healthy' : 'health-item unhealthy';
    const statusText = element.querySelector('.health-status-text');
    statusText.textContent = isHealthy ? '运行正常' : '服务异常';
}

function updateRecentActivity(data) {
    const activities = data.recentSeckill || data;
    const listElement = document.getElementById('activityList');
    
    if (!activities || activities.length === 0) {
        listElement.innerHTML = '<div style="text-align: center; color: #888; padding: 40px;">暂无秒杀记录</div>';
        return;
    }
    
    listElement.innerHTML = '';
    
    activities.forEach(activity => {
        const item = document.createElement('div');
        item.className = 'activity-item';
        
        const timestamp = parseInt(activity.timestamp) || Date.now();
        const time = new Date(timestamp);
        const timeStr = time.getHours().toString().padStart(2, '0') + ':' + 
                       time.getMinutes().toString().padStart(2, '0') + ':' + 
                       time.getSeconds().toString().padStart(2, '0');
        
        item.innerHTML = `
            <div>
                <strong>用户 ${activity.userId}</strong> 成功秒杀 
                <strong>商品 ${activity.productId}</strong>
                - 金额: <span style="color: #00ff88;">¥${activity.amount}</span>
            </div>
            <div class="activity-time">${timeStr}</div>
        `;
        
        listElement.appendChild(item);
    });
}

async function fetchDashboardData() {
    try {
        const response = await fetch('/api/monitoring/dashboard');
        if (!response.ok) {
            throw new Error('HTTP error! status: ' + response.status);
        }
        const data = await response.json();
        
        console.log('监控数据:', data);
        
        if (data) {
            updateMetrics(data);
            updateQPSChart(data);
            updateSuccessChart(data);
            updateHealthStatus(data);
            updateRecentActivity(data);
        }
    } catch (error) {
        console.error('获取监控数据失败:', error);
        showDefaultData();
    }
}

function showDefaultData() {
    updateMetrics({
        metrics: {
            currentQps: 0,
            onlineUsers: 0,
            totalRequests: 0,
            totalSuccess: 0,
            totalFail: 0,
            successRate: 0
        }
    });
    
    const now = new Date();
    const defaultHistory = [];
    for (let i = 9; i >= 0; i--) {
        defaultHistory.push({
            time: now.getTime() - i * 60000,
            qps: 0
        });
    }
    updateQPSChart({ qpsHistory: defaultHistory });
    
    updateSuccessChart({
        metrics: { totalSuccess: 0, totalFail: 0 }
    });
    
    updateHealthStatus({
        health: { redis: 'healthy', mysql: 'healthy', rabbitmq: 'healthy' }
    });
}

function startAutoRefresh() {
    fetchDashboardData();
    setInterval(fetchDashboardData, 3000);
}

window.addEventListener('resize', () => {
    qpsChart?.resize();
    successChart?.resize();
});

document.addEventListener('DOMContentLoaded', () => {
    console.log('监控大屏页面加载完成');
    initCharts();
    showDefaultData();
    startAutoRefresh();
});
