var doc = <root attr="1"><item id="a">first</item><item id="b">{1 + 1}</item></root>;
var items = doc.item;
var x = <a>text &amp; more</a>;
log(doc.item.(@id == 'b').toString());
log(doc..item.length());
