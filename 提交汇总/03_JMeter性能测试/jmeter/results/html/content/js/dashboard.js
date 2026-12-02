/*
   Licensed to the Apache Software Foundation (ASF) under one or more
   contributor license agreements.  See the NOTICE file distributed with
   this work for additional information regarding copyright ownership.
   The ASF licenses this file to You under the Apache License, Version 2.0
   (the "License"); you may not use this file except in compliance with
   the License.  You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
var showControllersOnly = false;
var seriesFilter = "";
var filtersOnlySampleSeries = true;

/*
 * Add header in statistics table to group metrics by category
 * format
 *
 */
function summaryTableHeader(header) {
    var newRow = header.insertRow(-1);
    newRow.className = "tablesorter-no-sort";
    var cell = document.createElement('th');
    cell.setAttribute("data-sorter", false);
    cell.colSpan = 1;
    cell.innerHTML = "Requests";
    newRow.appendChild(cell);

    cell = document.createElement('th');
    cell.setAttribute("data-sorter", false);
    cell.colSpan = 3;
    cell.innerHTML = "Executions";
    newRow.appendChild(cell);

    cell = document.createElement('th');
    cell.setAttribute("data-sorter", false);
    cell.colSpan = 7;
    cell.innerHTML = "Response Times (ms)";
    newRow.appendChild(cell);

    cell = document.createElement('th');
    cell.setAttribute("data-sorter", false);
    cell.colSpan = 1;
    cell.innerHTML = "Throughput";
    newRow.appendChild(cell);

    cell = document.createElement('th');
    cell.setAttribute("data-sorter", false);
    cell.colSpan = 2;
    cell.innerHTML = "Network (KB/sec)";
    newRow.appendChild(cell);
}

/*
 * Populates the table identified by id parameter with the specified data and
 * format
 *
 */
function createTable(table, info, formatter, defaultSorts, seriesIndex, headerCreator) {
    var tableRef = table[0];

    // Create header and populate it with data.titles array
    var header = tableRef.createTHead();

    // Call callback is available
    if(headerCreator) {
        headerCreator(header);
    }

    var newRow = header.insertRow(-1);
    for (var index = 0; index < info.titles.length; index++) {
        var cell = document.createElement('th');
        cell.innerHTML = info.titles[index];
        newRow.appendChild(cell);
    }

    var tBody;

    // Create overall body if defined
    if(info.overall){
        tBody = document.createElement('tbody');
        tBody.className = "tablesorter-no-sort";
        tableRef.appendChild(tBody);
        var newRow = tBody.insertRow(-1);
        var data = info.overall.data;
        for(var index=0;index < data.length; index++){
            var cell = newRow.insertCell(-1);
            cell.innerHTML = formatter ? formatter(index, data[index]): data[index];
        }
    }

    // Create regular body
    tBody = document.createElement('tbody');
    tableRef.appendChild(tBody);

    var regexp;
    if(seriesFilter) {
        regexp = new RegExp(seriesFilter, 'i');
    }
    // Populate body with data.items array
    for(var index=0; index < info.items.length; index++){
        var item = info.items[index];
        if((!regexp || filtersOnlySampleSeries && !info.supportsControllersDiscrimination || regexp.test(item.data[seriesIndex]))
                &&
                (!showControllersOnly || !info.supportsControllersDiscrimination || item.isController)){
            if(item.data.length > 0) {
                var newRow = tBody.insertRow(-1);
                for(var col=0; col < item.data.length; col++){
                    var cell = newRow.insertCell(-1);
                    cell.innerHTML = formatter ? formatter(col, item.data[col]) : item.data[col];
                }
            }
        }
    }

    // Add support of columns sort
    table.tablesorter({sortList : defaultSorts});
}

$(document).ready(function() {

    // Customize table sorter default options
    $.extend( $.tablesorter.defaults, {
        theme: 'blue',
        cssInfoBlock: "tablesorter-no-sort",
        widthFixed: true,
        widgets: ['zebra']
    });

    var data = {"OkPercent": 100.0, "KoPercent": 0.0};
    var dataset = [
        {
            "label" : "FAIL",
            "data" : data.KoPercent,
            "color" : "#FF6347"
        },
        {
            "label" : "PASS",
            "data" : data.OkPercent,
            "color" : "#9ACD32"
        }];
    $.plot($("#flot-requests-summary"), dataset, {
        series : {
            pie : {
                show : true,
                radius : 1,
                label : {
                    show : true,
                    radius : 3 / 4,
                    formatter : function(label, series) {
                        return '<div style="font-size:8pt;text-align:center;padding:2px;color:white;">'
                            + label
                            + '<br/>'
                            + Math.round10(series.percent, -2)
                            + '%</div>';
                    },
                    background : {
                        opacity : 0.5,
                        color : '#000'
                    }
                }
            }
        },
        legend : {
            show : true
        }
    });

    // Creates APDEX table
    createTable($("#apdexTable"), {"supportsControllersDiscrimination": true, "overall": {"data": [0.9529411764705882, 500, 1500, "Total"], "isController": false}, "titles": ["Apdex", "T (Toleration threshold)", "F (Frustration threshold)", "Label"], "items": [{"data": [0.75, 500, 1500, "POST_创建预约"], "isController": false}, {"data": [0.75, 500, 1500, "POST_提交问题上报"], "isController": false}, {"data": [1.0, 500, 1500, "GET_用户详情"], "isController": false}, {"data": [1.0, 500, 1500, "POST_用户注册"], "isController": false}, {"data": [0.75, 500, 1500, "POST_管理员登录"], "isController": false}, {"data": [1.0, 500, 1500, "GET_用户列表"], "isController": false}, {"data": [0.875, 500, 1500, "TC01_登录鉴权事务"], "isController": true}, {"data": [1.0, 500, 1500, "GET_我的预约列表"], "isController": false}, {"data": [1.0, 500, 1500, "GET_查询可用座位"], "isController": false}, {"data": [0.75, 500, 1500, "TC03_预约办理事务"], "isController": true}, {"data": [1.0, 500, 1500, "GET_按自习室查询座位"], "isController": false}, {"data": [1.0, 500, 1500, "TC02_座位查询事务"], "isController": true}, {"data": [1.0, 500, 1500, "POST_取消预约"], "isController": false}, {"data": [0.75, 500, 1500, "TC04_问题上报处理事务"], "isController": true}, {"data": [1.0, 500, 1500, "POST_处理问题上报"], "isController": false}, {"data": [1.0, 500, 1500, "POST_受理问题上报"], "isController": false}, {"data": [1.0, 500, 1500, "GET_管理端待办问题列表"], "isController": false}, {"data": [1.0, 500, 1500, "GET_办理后预约列表"], "isController": false}, {"data": [1.0, 500, 1500, "GET_封禁申请列表"], "isController": false}, {"data": [1.0, 500, 1500, "GET_全部座位列表"], "isController": false}, {"data": [1.0, 500, 1500, "GET_预约详情"], "isController": false}, {"data": [0.9375, 500, 1500, "POST_用户登录"], "isController": false}, {"data": [1.0, 500, 1500, "GET_我的问题上报列表"], "isController": false}]}, function(index, item){
        switch(index){
            case 0:
                item = item.toFixed(3);
                break;
            case 1:
            case 2:
                item = formatDuration(item);
                break;
        }
        return item;
    }, [[0, 0]], 3);

    // Create statistics table
    createTable($("#statisticsTable"), {"supportsControllersDiscrimination": true, "overall": {"data": ["Total", 144, 0, 0.0, 90.2569444444444, 3, 624, 14.5, 426.5, 569.0, 621.75, 100.48848569434753, 372.2066087316818, 23.61741102581996], "isController": false}, "titles": ["Label", "#Samples", "FAIL", "Error %", "Average", "Min", "Max", "Median", "90th pct", "95th pct", "99th pct", "Transactions/s", "Received", "Sent"], "items": [{"data": ["POST_创建预约", 8, 0, 0.0, 309.99999999999994, 11, 624, 291.0, 624.0, 624.0, 624.0, 10.15228426395939, 5.680916878172589, 3.03378807106599], "isController": false}, {"data": ["POST_提交问题上报", 2, 0, 0.0, 313.0, 8, 618, 313.0, 618.0, 618.0, 618.0, 2.6455026455026456, 1.5345982142857142, 0.7853835978835979], "isController": false}, {"data": ["GET_用户详情", 8, 0, 0.0, 86.75, 4, 177, 72.0, 177.0, 177.0, 177.0, 11.560693641618496, 5.12836434248555, 2.280527456647399], "isController": false}, {"data": ["POST_用户注册", 8, 0, 0.0, 226.62499999999997, 6, 450, 228.0, 450.0, 450.0, 450.0, 15.267175572519083, 7.067032442748092, 4.249165076335878], "isController": false}, {"data": ["POST_管理员登录", 2, 0, 0.0, 287.0, 5, 569, 287.0, 569.0, 569.0, 569.0, 1.4892032762472078, 0.6602522338049144, 0.38829811988086377], "isController": false}, {"data": ["GET_用户列表", 8, 0, 0.0, 27.625, 8, 48, 27.5, 48.0, 48.0, 48.0, 86.0215053763441, 1749.926495295699, 16.801075268817204], "isController": false}, {"data": ["TC01_登录鉴权事务", 8, 0, 0.0, 239.25, 8, 744, 83.0, 744.0, 744.0, 744.0, 5.843681519357195, 5.184555332359387, 2.6735984295105917], "isController": true}, {"data": ["GET_我的预约列表", 8, 0, 0.0, 57.875, 12, 163, 25.5, 163.0, 163.0, 163.0, 25.31645569620253, 78.71835443037975, 5.340189873417722], "isController": false}, {"data": ["GET_查询可用座位", 8, 0, 0.0, 69.25000000000001, 7, 124, 68.5, 124.0, 124.0, 124.0, 20.253164556962027, 142.30617088607593, 5.142405063291139], "isController": false}, {"data": ["TC03_预约办理事务", 8, 0, 0.0, 516.125, 29, 1286, 353.0, 1286.0, 1286.0, 1286.0, 5.394470667565745, 11.584415037086986, 5.383934592043156], "isController": true}, {"data": ["GET_按自习室查询座位", 8, 0, 0.0, 59.0, 8, 132, 52.0, 132.0, 132.0, 132.0, 16.46090534979424, 60.25752314814815, 4.067001028806584], "isController": false}, {"data": ["TC02_座位查询事务", 8, 0, 0.0, 141.75, 34, 245, 138.5, 245.0, 245.0, 245.0, 13.675213675213675, 242.23424145299145, 9.52190170940171], "isController": true}, {"data": ["POST_取消预约", 8, 0, 0.0, 45.75, 7, 87, 40.5, 87.0, 87.0, 87.0, 45.97701149425287, 26.917205459770116, 10.686063218390805], "isController": false}, {"data": ["TC04_问题上报处理事务", 2, 0, 0.0, 671.0, 31, 1311, 671.0, 1311.0, 1311.0, 1311.0, 1.3745704467353952, 3.1458064862542954, 1.5517611683848795], "isController": true}, {"data": ["POST_处理问题上报", 2, 0, 0.0, 16.5, 12, 21, 16.5, 21.0, 21.0, 21.0, 37.73584905660377, 24.782576650943398, 11.571344339622641], "isController": false}, {"data": ["POST_受理问题上报", 2, 0, 0.0, 54.5, 6, 103, 54.5, 103.0, 103.0, 103.0, 13.888888888888888, 8.449978298611112, 3.675672743055556], "isController": false}, {"data": ["GET_管理端待办问题列表", 8, 0, 0.0, 8.5, 6, 12, 8.5, 12.0, 12.0, 12.0, 89.8876404494382, 284.41011235955057, 19.048455056179776], "isController": false}, {"data": ["GET_办理后预约列表", 8, 0, 0.0, 19.0, 11, 28, 18.0, 28.0, 28.0, 28.0, 78.43137254901961, 707.9886642156863, 16.544117647058826], "isController": false}, {"data": ["GET_封禁申请列表", 8, 0, 0.0, 13.25, 9, 19, 13.0, 19.0, 19.0, 19.0, 91.95402298850574, 746.2284482758621, 20.563936781609197], "isController": false}, {"data": ["GET_全部座位列表", 8, 0, 0.0, 13.500000000000002, 7, 21, 13.0, 21.0, 21.0, 21.0, 27.874564459930312, 195.85692508710804, 5.44425087108014], "isController": false}, {"data": ["GET_预约详情", 8, 0, 0.0, 10.75, 3, 26, 7.5, 26.0, 26.0, 26.0, 44.9438202247191, 25.127282303370787, 9.260884831460675], "isController": false}, {"data": ["POST_用户登录", 24, 0, 0.0, 151.29166666666666, 3, 569, 12.0, 569.0, 569.0, 569.0, 17.531044558071585, 7.775406318480643, 4.565376186997809], "isController": false}, {"data": ["GET_我的问题上报列表", 8, 0, 0.0, 55.12500000000001, 10, 159, 28.0, 159.0, 159.0, 159.0, 26.490066225165563, 18.18281767384106, 5.432533112582782], "isController": false}]}, function(index, item){
        switch(index){
            // Errors pct
            case 3:
                item = item.toFixed(2) + '%';
                break;
            // Mean
            case 4:
            // Mean
            case 7:
            // Median
            case 8:
            // Percentile 1
            case 9:
            // Percentile 2
            case 10:
            // Percentile 3
            case 11:
            // Throughput
            case 12:
            // Kbytes/s
            case 13:
            // Sent Kbytes/s
                item = item.toFixed(2);
                break;
        }
        return item;
    }, [[0, 0]], 0, summaryTableHeader);

    // Create error table
    createTable($("#errorsTable"), {"supportsControllersDiscrimination": false, "titles": ["Type of error", "Number of errors", "% in errors", "% in all samples"], "items": []}, function(index, item){
        switch(index){
            case 2:
            case 3:
                item = item.toFixed(2) + '%';
                break;
        }
        return item;
    }, [[1, 1]]);

        // Create top5 errors by sampler
    createTable($("#top5ErrorsBySamplerTable"), {"supportsControllersDiscrimination": false, "overall": {"data": ["Total", 144, 0, "", "", "", "", "", "", "", "", "", ""], "isController": false}, "titles": ["Sample", "#Samples", "#Errors", "Error", "#Errors", "Error", "#Errors", "Error", "#Errors", "Error", "#Errors", "Error", "#Errors"], "items": [{"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}, {"data": [], "isController": false}]}, function(index, item){
        return item;
    }, [[0, 0]], 0);

});
