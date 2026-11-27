"ui";
ui.layout(
    <vertical padding="16">
        <text id="title" text="标题" textSize="18sp" textColor="#ff0000"/>
        <input id="name" hint="请输入名字" w="*"/>
        <horizontal>
            <button id="ok" text="确定" style="Widget.AppCompat.Button.Colored"/>
            <button id="cancel" text="取消"/>
        </horizontal>
        <list id="list"><text text="{{this.name}}"/></list>
    </vertical>
);
ui.ok.on('click', () => {
    let name = ui.name.text();
    if (name.length < 2 && name !== '') toast('太短');
    else toast(`你好, ${name}`);
});
let n = 1 < 2 ? 1 : 2;
